import { ref } from 'vue'
import { showToast } from 'vant'
import { extractErrorMessage } from '@/api/request'
import { transcribeVoice } from '@/api/voice'
import voiceRecorderWorkletUrl from './voiceRecorderWorklet.js?url'

export interface VoiceInputAdapter {
  getText: () => string
  setText: (text: string) => void
  onSendCommand?: (text: string) => boolean
}

type AudioContextConstructor = typeof AudioContext

interface AudioContextWindow extends Window {
  AudioContext?: AudioContextConstructor
  webkitAudioContext?: AudioContextConstructor
}

interface PartialResult {
  token: number
  text: string
  snapshotSamples: number
}

const TARGET_SAMPLE_RATE = 16000
const MAX_RECORDING_SECONDS = 60
const MIN_RECORDING_SECONDS = 0.25
const MIN_SPEECH_RMS = 0.00005
const AUDIBLE_RMS = 0.00025
const PARTIAL_INTERVAL_MS = 800
const PARTIAL_MIN_SECONDS = 0.6
const PARTIAL_TAIL_TOLERANCE_SECONDS = 0.12
const SEGMENT_END_SILENCE_MS = 160

/** 正在录音，采集浏览器麦克风。 */
const listening = ref(false)
/** 已点击麦克风，正在等待浏览器/系统授权并打开输入设备。 */
const requesting = ref(false)
/** 已停止录音，正在等待 Fun-ASR-Nano 返回文字。 */
const transcribing = ref(false)
/** 最近一次语音输入错误，保留在页面上方便定位，不随提示自动消失。 */
const error = ref('')
/** 当前录音秒数。 */
const elapsedSeconds = ref(0)
/** 实时麦克风输入音量（0-100）。 */
const inputLevel = ref(0)
/** 当前实际使用的麦克风名称。 */
const captureDeviceLabel = ref('')

let adapter: VoiceInputAdapter | null = null
let session = 0
let seedText = ''
let captureSampleRate = TARGET_SAMPLE_RATE
let mediaStream: MediaStream | null = null
let audioContext: AudioContext | null = null
let sourceNode: MediaStreamAudioSourceNode | null = null
let processorNode: ScriptProcessorNode | null = null
let workletNode: AudioWorkletNode | null = null
let silentGain: GainNode | null = null
let maxDurationTimer: number | undefined
let elapsedTimer: number | undefined
let partialTimer: number | undefined

let segmentId = 0
let segmentChunks: Float32Array[] = []
let segmentSamples = 0
let segmentSpeechDetected = false
let segmentSilenceSamples = 0
let committedText = ''
let currentPartial: PartialResult | null = null
let partialTask: { token: number; promise: Promise<PartialResult | null> } | null = null
let segmentQueue: Promise<void> = Promise.resolve()
let hasAudibleInput = false

function getAudioContextConstructor(): AudioContextConstructor | null {
  if (typeof window === 'undefined') return null
  const audioWindow = window as AudioContextWindow
  return audioWindow.AudioContext || audioWindow.webkitAudioContext || null
}

function microphoneErrorMessage(caught: unknown) {
  if (caught instanceof DOMException) {
    if (caught.name === 'NotAllowedError' || caught.name === 'SecurityError') {
      return '未获得麦克风权限，请在浏览器地址栏允许麦克风访问后重试'
    }
    if (caught.name === 'NotFoundError' || caught.name === 'DevicesNotFoundError') {
      return '未检测到可用的麦克风设备'
    }
    if (caught.name === 'NotReadableError' || caught.name === 'TrackStartError') {
      return '麦克风正被其他程序占用，请关闭占用后重试'
    }
  }
  return '无法启动麦克风录音，请检查麦克风设备后重试'
}

function joinSpeechText(base: string, spoken: string) {
  if (!spoken) return base
  if (!base || /[\s，。！？、；：,.!?;:]$/.test(base)) return `${base}${spoken}`
  return `${base} ${spoken}`
}

function sanitizeTranscript(text: string) {
  return text
    .replace(/(?<![A-Za-z0-9_])\/sil(?![A-Za-z0-9_])/gi, ' ')
    .replace(/(?:<\|?|\[)sil(?:>|\]|\|>)/gi, ' ')
    .replace(/^[\s，。！？、；：,.!?;:]+/, '')
    .replace(/\s+/g, ' ')
    .trim()
}

function parseSendCommand(text: string) {
  const trimmed = text.trim()
  const match = /发送[\s，。！？、；：,.!?;:]*$/.exec(trimmed)
  if (!match) return null
  const content = trimmed
    .slice(0, match.index)
    .trim()
    .replace(/[\s，,、；;：:]+$/, '')
  return { content }
}

function resetSegmentState() {
  segmentId += 1
  segmentChunks = []
  segmentSamples = 0
  segmentSpeechDetected = false
  segmentSilenceSamples = 0
  committedText = ''
  currentPartial = null
  partialTask = null
}

function cleanupCapture() {
  window.clearTimeout(maxDurationTimer)
  maxDurationTimer = undefined
  window.clearInterval(elapsedTimer)
  elapsedTimer = undefined
  window.clearInterval(partialTimer)
  partialTimer = undefined
  if (workletNode) {
    workletNode.port.onmessage = null
    workletNode.disconnect()
    workletNode = null
  }
  if (processorNode) {
    processorNode.onaudioprocess = null
    processorNode.disconnect()
    processorNode = null
  }
  sourceNode?.disconnect()
  sourceNode = null
  silentGain?.disconnect()
  silentGain = null
  mediaStream?.getTracks().forEach((track) => track.stop())
  mediaStream = null
  if (audioContext) {
    const context = audioContext
    audioContext = null
    void context.close().catch(() => {})
  }
  inputLevel.value = 0
}

function renderDraft() {
  const partial = currentPartial && currentPartial.token === segmentId ? currentPartial.text : ''
  const spoken = joinSpeechText(committedText, partial)
  adapter?.setText(joinSpeechText(seedText, spoken))
}

function boostQuietAudio(samples: Float32Array) {
  let peak = 0
  for (let index = 0; index < samples.length; index += 1) {
    const value = Math.abs(samples[index])
    if (value > peak) peak = value
  }
  if (peak <= MIN_SPEECH_RMS) return samples
  const gain = Math.min(12, 0.18 / peak)
  if (gain <= 1) return samples
  const boosted = new Float32Array(samples.length)
  for (let index = 0; index < samples.length; index += 1) {
    boosted[index] = Math.max(-1, Math.min(1, samples[index] * gain))
  }
  return boosted
}

function audioBlockRms(channel: Float32Array) {
  let sum = 0
  for (let index = 0; index < channel.length; index += 1) {
    const value = channel[index]
    sum += value * value
  }
  return Math.sqrt(sum / Math.max(1, channel.length))
}

function appendCapturedSamples(currentSession: number, channel: Float32Array) {
  if (currentSession !== session || !listening.value || !channel.length) return
  const rms = audioBlockRms(channel)
  if (rms >= AUDIBLE_RMS) hasAudibleInput = true
  const level = Math.min(100, Math.round(rms * 8000))
  inputLevel.value = Math.round(inputLevel.value * 0.65 + level * 0.35)

  if (rms >= AUDIBLE_RMS) {
    segmentSpeechDetected = true
    segmentSilenceSamples = 0
    segmentChunks.push(new Float32Array(channel))
    segmentSamples += channel.length
    return
  }
  if (!segmentSpeechDetected) return

  segmentChunks.push(new Float32Array(channel))
  segmentSamples += channel.length
  segmentSilenceSamples += channel.length
  if ((segmentSilenceSamples / captureSampleRate) * 1000 >= SEGMENT_END_SILENCE_MS) {
    finalizeCurrentSegment(currentSession)
  }
}

function preferredMicrophoneId(devices: MediaDeviceInfo[]) {
  const inputs = devices.filter((device) => device.kind === 'audioinput' && device.deviceId)
  if (!inputs.length) return ''
  const virtualPattern = /(virtual|todesk|vb-audio|cable|stereo mix|loopback|虚拟)/i
  const physicalPattern = /(麦克风阵列|microphone array|realtek|intel|智音|built-in|内置|内建)/i
  const preferred =
    inputs.find((device) => physicalPattern.test(device.label) && !virtualPattern.test(device.label)) ||
    inputs.find((device) => !virtualPattern.test(device.label)) ||
    inputs[0]
  return preferred?.deviceId || ''
}

async function selectPreferredMicrophone(stream: MediaStream) {
  try {
    const devices = await navigator.mediaDevices.enumerateDevices()
    const targetId = preferredMicrophoneId(devices)
    const currentId = stream.getAudioTracks()[0]?.getSettings().deviceId || ''
    if (!targetId || targetId === currentId) {
      captureDeviceLabel.value = stream.getAudioTracks()[0]?.label || ''
      return stream
    }
    const preferredStream = await navigator.mediaDevices.getUserMedia({
      audio: {
        deviceId: { exact: targetId },
        channelCount: 1,
        echoCancellation: true,
        noiseSuppression: true,
        autoGainControl: true,
      },
    })
    stream.getTracks().forEach((track) => track.stop())
    captureDeviceLabel.value = preferredStream.getAudioTracks()[0]?.label || ''
    return preferredStream
  } catch {
    captureDeviceLabel.value = stream.getAudioTracks()[0]?.label || ''
    return stream
  }
}

function attachScriptProcessorCapture(
  context: AudioContext,
  stream: MediaStream,
  currentSession: number,
) {
  if (typeof context.createScriptProcessor !== 'function') {
    throw new Error('audio-capture-unavailable')
  }
  const source = context.createMediaStreamSource(stream)
  sourceNode = source
  const processor = context.createScriptProcessor(4096, 1, 1)
  processorNode = processor
  const output = context.createGain()
  output.gain.value = 0
  silentGain = output
  processor.onaudioprocess = (event) => {
    appendCapturedSamples(currentSession, event.inputBuffer.getChannelData(0))
  }
  source.connect(processor)
  processor.connect(output)
  output.connect(context.destination)
}

async function attachAudioWorkletCapture(
  context: AudioContext,
  stream: MediaStream,
  currentSession: number,
) {
  if (!context.audioWorklet || typeof AudioWorkletNode === 'undefined') return false
  try {
    await context.audioWorklet.addModule(voiceRecorderWorkletUrl)
    if (currentSession !== session || !requesting.value || audioContext !== context) return true
    const source = context.createMediaStreamSource(stream)
    sourceNode = source
    const node = new AudioWorkletNode(context, 'harness-voice-recorder', {
      numberOfInputs: 1,
      numberOfOutputs: 1,
      outputChannelCount: [1],
    })
    workletNode = node
    node.port.onmessage = (event: MessageEvent<Float32Array>) => {
      appendCapturedSamples(currentSession, event.data)
    }
    source.connect(node)
    node.connect(context.destination)
    return true
  } catch (workletError) {
    console.warn('[voice] AudioWorklet 初始化失败，尝试使用兼容录音节点', workletError)
    return false
  }
}

function startElapsedTimer(currentSession: number) {
  window.clearInterval(elapsedTimer)
  elapsedSeconds.value = 0
  const startedAt = performance.now()
  elapsedTimer = window.setInterval(() => {
    if (currentSession !== session || !listening.value) return
    elapsedSeconds.value = Math.floor((performance.now() - startedAt) / 1000)
  }, 250)
}

function startPartialLoop(currentSession: number) {
  window.clearInterval(partialTimer)
  partialTimer = window.setInterval(() => {
    if (currentSession !== session || !listening.value) return
    void requestPartialTranscription(currentSession)
  }, PARTIAL_INTERVAL_MS)
}

function concatenateChunks(parts: Float32Array[], sampleCount: number) {
  const merged = new Float32Array(sampleCount)
  let offset = 0
  for (const part of parts) {
    const remaining = sampleCount - offset
    if (remaining <= 0) break
    if (part.length <= remaining) {
      merged.set(part, offset)
      offset += part.length
    } else {
      merged.set(part.subarray(0, remaining), offset)
      offset = sampleCount
    }
  }
  return merged
}

function resampleToTarget(input: Float32Array, inputRate: number) {
  if (inputRate === TARGET_SAMPLE_RATE) return input
  const outputLength = Math.max(1, Math.round((input.length * TARGET_SAMPLE_RATE) / inputRate))
  const output = new Float32Array(outputLength)
  const ratio = inputRate / TARGET_SAMPLE_RATE
  for (let index = 0; index < outputLength; index += 1) {
    const position = index * ratio
    const lower = Math.min(input.length - 1, Math.floor(position))
    const upper = Math.min(input.length - 1, lower + 1)
    const fraction = position - lower
    output[index] = input[lower] + (input[upper] - input[lower]) * fraction
  }
  return output
}

function writeAscii(view: DataView, offset: number, value: string) {
  for (let index = 0; index < value.length; index += 1) {
    view.setUint8(offset + index, value.charCodeAt(index))
  }
}

function encodeWav(samples: Float32Array, sampleRate: number) {
  const dataSize = samples.length * 2
  const buffer = new ArrayBuffer(44 + dataSize)
  const view = new DataView(buffer)
  writeAscii(view, 0, 'RIFF')
  view.setUint32(4, 36 + dataSize, true)
  writeAscii(view, 8, 'WAVE')
  writeAscii(view, 12, 'fmt ')
  view.setUint32(16, 16, true)
  view.setUint16(20, 1, true)
  view.setUint16(22, 1, true)
  view.setUint32(24, sampleRate, true)
  view.setUint32(28, sampleRate * 2, true)
  view.setUint16(32, 2, true)
  view.setUint16(34, 16, true)
  writeAscii(view, 36, 'data')
  view.setUint32(40, dataSize, true)
  let offset = 44
  for (let index = 0; index < samples.length; index += 1) {
    const clamped = Math.max(-1, Math.min(1, samples[index]))
    view.setInt16(offset, clamped < 0 ? clamped * 0x8000 : clamped * 0x7fff, true)
    offset += 2
  }
  return new Blob([buffer], { type: 'audio/wav' })
}

async function recognizeSpeech(parts: Float32Array[], sampleCount: number, inputRate: number) {
  if (!sampleCount || inputRate <= 0) return ''
  const merged = concatenateChunks(parts, sampleCount)
  const samples = resampleToTarget(merged, inputRate)
  if (samples.length / TARGET_SAMPLE_RATE < MIN_RECORDING_SECONDS) return ''
  const rawRms = Math.sqrt(
    samples.reduce((sum, value) => sum + value * value, 0) / Math.max(1, samples.length),
  )
  if (rawRms < MIN_SPEECH_RMS) return ''
  const wav = encodeWav(boostQuietAudio(samples), TARGET_SAMPLE_RATE)
  const result = await transcribeVoice(wav, 'zh')
  return sanitizeTranscript(result.text)
}

function requestPartialTranscription(currentSession: number) {
  if (partialTask || currentSession !== session || !listening.value || !segmentSpeechDetected) {
    return
  }
  if (segmentSamples / captureSampleRate < PARTIAL_MIN_SECONDS) return
  const token = segmentId
  const snapshotSamples = segmentSamples
  const snapshotRate = captureSampleRate
  const parts = segmentChunks.slice()
  const requestPromise = recognizeSpeech(parts, snapshotSamples, snapshotRate)
    .then((text): PartialResult | null =>
      text ? { token, text, snapshotSamples } : null,
    )
    .catch(() => null)
  partialTask = { token, promise: requestPromise }
  void requestPromise.then((result) => {
    if (partialTask?.promise === requestPromise) partialTask = null
    if (result && result.token === segmentId && listening.value) {
      const command = parseSendCommand(result.text)
      if (command) {
        const combined = joinSpeechText(committedText, command.content)
        commitSendCommand(currentSession, combined)
        return
      }
      currentPartial = result
      renderDraft()
    }
  })
}

function commitSendCommand(currentSession: number, content: string) {
  if (currentSession !== session) return false
  const text = joinSpeechText(seedText, content)
  cancelVoiceInput()
  error.value = ''
  adapter?.setText(text)
  adapter?.onSendCommand?.(text)
  return true
}

function applySegmentText(currentSession: number, text: string) {
  if (currentSession !== session || !text) return
  const command = parseSendCommand(text)
  if (command) {
    const combined = joinSpeechText(committedText, command.content)
    commitSendCommand(currentSession, combined)
    return
  }
  committedText = joinSpeechText(committedText, text)
  currentPartial = null
  renderDraft()
}

function finalizeCurrentSegment(currentSession: number) {
  if (currentSession !== session || !segmentSpeechDetected || !segmentSamples) {
    segmentChunks = []
    segmentSamples = 0
    segmentSpeechDetected = false
    segmentSilenceSamples = 0
    return
  }
  const token = segmentId
  const parts = segmentChunks.slice()
  const inputRate = captureSampleRate
  const trailingSilenceToTrim = Math.max(
    0,
    segmentSilenceSamples - Math.round(inputRate * 0.06),
  )
  const sampleCount = Math.max(0, segmentSamples - trailingSilenceToTrim)
  const knownPartial = currentPartial?.token === token ? currentPartial : null
  const attachedPartial = partialTask?.token === token ? partialTask.promise : null

  segmentId += 1
  segmentChunks = []
  segmentSamples = 0
  segmentSpeechDetected = false
  segmentSilenceSamples = 0
  currentPartial = null
  partialTask = null

  segmentQueue = segmentQueue.then(async () => {
    if (currentSession !== session) return
    try {
      let partial = knownPartial
      if (attachedPartial) {
        const pending = await attachedPartial
        if (pending?.token === token) partial = pending
      }
      if (currentSession !== session) return
      const tolerance = Math.round(inputRate * PARTIAL_TAIL_TOLERANCE_SECONDS)
      const text =
        partial?.text && partial.snapshotSamples >= sampleCount - tolerance
          ? partial.text
          : await recognizeSpeech(parts, sampleCount, inputRate)
      if (currentSession !== session || !text) return
      applySegmentText(currentSession, text)
    } catch (caught) {
      if (currentSession === session) {
        error.value = extractErrorMessage(caught)
        showToast({ type: 'fail', message: error.value })
      }
    }
  })
}

async function openMicrophone(currentSession: number, context: AudioContext) {
  try {
    let stream = await navigator.mediaDevices.getUserMedia({
      audio: {
        channelCount: 1,
        echoCancellation: true,
        noiseSuppression: true,
        autoGainControl: true,
      },
    })
    stream = await selectPreferredMicrophone(stream)
    if (currentSession !== session || !requesting.value) {
      stream.getTracks().forEach((track) => track.stop())
      return
    }
    if (audioContext !== context || context.state === 'closed') {
      stream.getTracks().forEach((track) => track.stop())
      return
    }

    mediaStream = stream
    captureSampleRate = context.sampleRate
    if (context.state === 'suspended') {
      void context.resume().catch(() => {})
    }
    if (currentSession !== session || !requesting.value || audioContext !== context) return

    const workletAttached = await attachAudioWorkletCapture(context, stream, currentSession)
    if (currentSession !== session || !requesting.value || audioContext !== context) return
    if (!workletAttached) {
      attachScriptProcessorCapture(context, stream, currentSession)
    }
    listening.value = true
    requesting.value = false
    startElapsedTimer(currentSession)
    startPartialLoop(currentSession)

    maxDurationTimer = window.setTimeout(() => {
      if (currentSession === session && listening.value) stopVoiceInput()
    }, MAX_RECORDING_SECONDS * 1000)

    window.setTimeout(() => {
      if (currentSession === session && listening.value && !hasAudibleInput) {
        const deviceText = captureDeviceLabel.value ? `（当前设备：${captureDeviceLabel.value}）` : ''
        error.value = `没有采集到有效麦克风声音${deviceText}，请在 Chrome 站点设置中改选“麦克风阵列（英特尔智音技术）”，不要选择 ToDesk Virtual Audio`
        showToast({ type: 'fail', message: error.value })
      }
    }, 3000)
  } catch (caught) {
    if (currentSession !== session) return
    cleanupCapture()
    listening.value = false
    requesting.value = false
    const message = microphoneErrorMessage(caught)
    error.value = message
    showToast({ type: 'fail', message })
  }
}

function startVoiceInput() {
  if (requesting.value || listening.value || transcribing.value) return true
  if (typeof window === 'undefined' || typeof navigator === 'undefined') return false
  if (!window.isSecureContext) {
    showToast({ type: 'fail', message: '语音输入需要通过 HTTPS 或 localhost 访问，当前页面无法使用麦克风' })
    return false
  }
  if (!navigator.mediaDevices?.getUserMedia || !getAudioContextConstructor()) {
    showToast({ type: 'fail', message: '当前浏览器不支持麦克风录音，请使用最新版 Chrome 或 Edge' })
    return false
  }

  const currentSession = ++session
  error.value = ''
  const AudioContextClass = getAudioContextConstructor()
  if (!AudioContextClass) return false
  let context: AudioContext
  try {
    context = new AudioContextClass()
    audioContext = context
    captureSampleRate = context.sampleRate
    if (context.state === 'suspended') {
      void context.resume().catch(() => {})
    }
  } catch {
    audioContext = null
    showToast({ type: 'fail', message: '无法初始化麦克风音频处理，请刷新页面后重试' })
    return false
  }
  seedText = adapter?.getText() ?? ''
  elapsedSeconds.value = 0
  inputLevel.value = 0
  captureDeviceLabel.value = ''
  hasAudibleInput = false
  resetSegmentState()
  segmentQueue = Promise.resolve()
  requesting.value = true
  void openMicrophone(currentSession, context)
  return true
}

function stopVoiceInput() {
  if (requesting.value && !listening.value) {
    session += 1
    requesting.value = false
    cleanupCapture()
    resetSegmentState()
    return
  }
  if (!listening.value) return
  const currentSession = session
  listening.value = false
  window.clearTimeout(maxDurationTimer)
  maxDurationTimer = undefined
  if (!audioContext) {
    session += 1
    cleanupCapture()
    resetSegmentState()
    return
  }

  const hadSpeech = hasAudibleInput
  cleanupCapture()
  if (!hadSpeech) {
    resetSegmentState()
    error.value = '没有检测到有效语音，请靠近麦克风后重试'
    showToast({ type: 'fail', message: error.value })
    return
  }
  transcribing.value = true
  finalizeCurrentSegment(currentSession)
  void segmentQueue.then(() => {
    if (currentSession === session) transcribing.value = false
  })
}

function cancelVoiceInput() {
  session += 1
  listening.value = false
  requesting.value = false
  transcribing.value = false
  cleanupCapture()
  resetSegmentState()
  segmentQueue = Promise.resolve()
}

export function registerVoiceInputAdapter(next: VoiceInputAdapter) {
  adapter = next
  return () => {
    if (adapter === next) adapter = null
  }
}

export function useVoiceInput() {
  return {
    listening,
    requesting,
    transcribing,
    error,
    elapsedSeconds,
    inputLevel,
    captureDeviceLabel,
    startVoiceInput,
    stopVoiceInput,
    cancelVoiceInput,
  }
}
