import { request } from './request'

export interface VoiceTranscriptionResult {
  text: string
  language: string
  durationSeconds: number
  processingMs: number
  model: string
}

/** 上传浏览器录制的 WAV 录音，由后端 Fun-ASR-Nano 转写成文字。 */
export function transcribeVoice(
  file: Blob,
  language = 'zh',
): Promise<VoiceTranscriptionResult> {
  const form = new FormData()
  form.append('file', file, 'voice-input.wav')
  form.append('language', language)
  return request.post<VoiceTranscriptionResult>('/voice/transcriptions', form, {
    timeout: 190000,
    silent: true,
  })
}
