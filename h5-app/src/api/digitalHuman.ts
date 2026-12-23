export type DigitalHumanState = 'idle' | 'connecting' | 'connected' | 'speaking' | 'error'

export interface DigitalHumanCallbacks {
  onState?: (state: DigitalHumanState, detail?: string) => void
  onStream?: (stream: MediaStream) => void
  onSpeakingChange?: (speaking: boolean) => void
}

export interface ActiveDigitalHumanProfile {
  id: number
  name: string
  avatarName?: string
  avatarId: string
  modelType: string
  ttsProvider: string
  voiceId: string
  voiceName: string
  voiceRate: number
  voicePitch: number
  voiceVolume: number
  extraConfig?: string | null
}

type SessionRecord = {
  session_id?: string
  state?: string
  status?: string
}

const env = import.meta.env
const DEFAULT_ICE_SERVERS: RTCIceServer[] = [{ urls: 'stun:stun.l.google.com:19302' }]

export function getDigitalHumanBaseUrl(): string {
  const configured = String(env.VITE_OPENTALKING_URL || '').trim()
  // 开发模式通过 Vite 代理访问本地 OpenTalking API；正式构建需要显式配置可达地址。
  const baseUrl = configured || (env.DEV ? '/opentalking' : '')
  return baseUrl.replace(/\/+$/, '')
}

export function isDigitalHumanEnabled(): boolean {
  return getDigitalHumanBaseUrl().length > 0
}

function candidateHost(): string {
  return String(env.VITE_OPENTALKING_MEDIA_HOST || '').trim()
}

/** OpenTalking 默认返回本机或 WSL 候选地址；经端口转发访问时可由环境变量统一改写。 */
export function rewriteCandidateHosts(sdp: string, host: string): string {
  if (!host) return sdp
  return sdp.replace(
    /^(a=candidate:\S+ \d+ \S+ \d+ )(\S+)( \d+ typ \S+.*)$/gm,
    (_line, prefix: string, _address: string, suffix: string) => `${prefix}${host}${suffix}`,
  )
}

function delay(ms: number) {
  return new Promise<void>((resolve) => window.setTimeout(resolve, ms))
}

function waitForIceGathering(pc: RTCPeerConnection, timeoutMs = 5000): Promise<void> {
  if (pc.iceGatheringState === 'complete') return Promise.resolve()
  return new Promise<void>((resolve) => {
    let settled = false
    const finish = () => {
      if (settled) return
      settled = true
      window.clearTimeout(timer)
      pc.removeEventListener('icegatheringstatechange', onChange)
      resolve()
    }
    const onChange = () => {
      if (pc.iceGatheringState === 'complete') finish()
    }
    const timer = window.setTimeout(finish, timeoutMs)
    pc.addEventListener('icegatheringstatechange', onChange)
  })
}

function errorDetail(payload: unknown, fallback: string): string {
  if (payload && typeof payload === 'object') {
    const detail = (payload as { detail?: unknown }).detail
    if (typeof detail === 'string' && detail.trim()) return detail.trim()
    if (Array.isArray(detail) && detail.length) {
      const first = detail[0] as { msg?: unknown }
      if (typeof first?.msg === 'string' && first.msg.trim()) return first.msg.trim()
    }
    const msg = (payload as { msg?: unknown }).msg
    if (typeof msg === 'string' && msg.trim()) return msg.trim()
  }
  return fallback
}

async function readJson<T>(response: Response): Promise<T> {
  const text = await response.text()
  if (!text) return {} as T
  try {
    return JSON.parse(text) as T
  } catch {
    return {} as T
  }
}

function parseProfileExtra(profile: ActiveDigitalHumanProfile | null): Record<string, unknown> {
  if (!profile?.extraConfig) return {}
  try {
    const parsed = JSON.parse(profile.extraConfig) as unknown
    return parsed && typeof parsed === 'object' && !Array.isArray(parsed)
      ? (parsed as Record<string, unknown>)
      : {}
  } catch {
    return {}
  }
}

export class DigitalHumanClient {
  private pc: RTCPeerConnection | null = null
  private sessionId = ''
  private pollToken = 0
  private speaking = false
  private connectPromise: Promise<void> | null = null
  private callbacks: DigitalHumanCallbacks
  private baseUrl: string
  private tokenKey: string
  private activeProfile: ActiveDigitalHumanProfile | null = null
  private profileLoadedAt = 0
  private connectedProfileKey = ''

  constructor(callbacks: DigitalHumanCallbacks = {}, tokenKey = 'h5_token') {
    this.callbacks = callbacks
    this.baseUrl = getDigitalHumanBaseUrl()
    this.tokenKey = tokenKey
  }

  private setState(state: DigitalHumanState, detail?: string) {
    this.callbacks.onState?.(state, detail)
  }

  private async loadActiveProfile(force = false): Promise<ActiveDigitalHumanProfile | null> {
    if (!force && this.activeProfile && Date.now() - this.profileLoadedAt < 15000) {
      return this.activeProfile
    }
    try {
      const apiBase = String(env.VITE_API_BASE_URL || '/api').replace(/\/+$/, '')
      const token = localStorage.getItem(this.tokenKey) || ''
      const headers: Record<string, string> = { Accept: 'application/json' }
      if (token) headers.Authorization = `Bearer ${token}`
      const response = await fetch(`${apiBase}/digital-human/active`, { headers })
      if (!response.ok) return this.activeProfile
      const profile = (await response.json()) as ActiveDigitalHumanProfile
      if (!profile || !profile.avatarId || !profile.voiceId) return this.activeProfile
      this.activeProfile = profile
      this.profileLoadedAt = Date.now()
      return profile
    } catch {
      return this.activeProfile
    }
  }

  private profileKey(profile: ActiveDigitalHumanProfile): string {
    return `${profile.avatarId}|${profile.modelType}`
  }

  private async jsonRequest<T>(path: string, init: RequestInit = {}): Promise<T> {
    if (!this.baseUrl) throw new Error('尚未配置 OpenTalking 服务地址')
    const response = await fetch(`${this.baseUrl}${path}`, {
      ...init,
      headers: {
        Accept: 'application/json',
        ...(init.body ? { 'Content-Type': 'application/json' } : {}),
        ...(init.headers || {}),
      },
    })
    const payload = await readJson<unknown>(response)
    if (!response.ok) {
      throw new Error(errorDetail(payload, `OpenTalking 请求失败（${response.status}）`))
    }
    return payload as T
  }

  private async loadIceConfig(): Promise<RTCConfiguration> {
    try {
      const config = await this.jsonRequest<{
        iceServers?: RTCIceServer[]
        iceTransportPolicy?: RTCIceTransportPolicy
      }>('/sessions/webrtc/ice-config')
      return {
        iceServers: Array.isArray(config.iceServers) && config.iceServers.length ? config.iceServers : DEFAULT_ICE_SERVERS,
        iceTransportPolicy:
          config.iceTransportPolicy === 'relay' || config.iceTransportPolicy === 'all'
            ? config.iceTransportPolicy
            : undefined,
      }
    } catch {
      return { iceServers: DEFAULT_ICE_SERVERS }
    }
  }

  private async waitForSessionReady(sessionId: string, timeoutMs = 180000): Promise<void> {
    const deadline = Date.now() + timeoutMs
    while (Date.now() < deadline) {
      const record = await this.jsonRequest<SessionRecord>(`/sessions/${encodeURIComponent(sessionId)}`)
      const state = String(record.state || record.status || '').toLowerCase()
      if (state === 'worker_ready' || state === 'ready' || state === 'speaking') return
      if (state === 'error' || state === 'closed') throw new Error(`OpenTalking 会话初始化失败：${state}`)
      await delay(750)
    }
    throw new Error('OpenTalking 会话初始化超时')
  }

  private async waitForPeerConnected(pc: RTCPeerConnection, timeoutMs = 15000): Promise<void> {
    const deadline = Date.now() + timeoutMs
    while (Date.now() < deadline) {
      if (pc !== this.pc) throw new Error('数字人连接已取消')
      if (pc.connectionState === 'connected') return
      if (pc.connectionState === 'failed' || pc.connectionState === 'closed') {
        throw new Error('数字人媒体通道连接失败，请检查 TURN 服务或网络')
      }
      await delay(100)
    }
    throw new Error('数字人媒体通道连接超时，请检查 TURN 服务或网络')
  }

  get connected() {
    return !!this.pc && !!this.sessionId && this.pc.connectionState !== 'closed'
  }

  get currentSessionId() {
    return this.sessionId
  }

  async connect(): Promise<void> {
    if (!this.baseUrl) {
      const message = '尚未配置 OpenTalking 服务地址'
      this.setState('error', message)
      throw new Error(message)
    }
    if (this.connected) return
    if (this.connectPromise) return this.connectPromise
    this.connectPromise = this.doConnect().finally(() => {
      this.connectPromise = null
    })
    return this.connectPromise
  }

  private async doConnect(): Promise<void> {
    this.setState('connecting')
    const pc = new RTCPeerConnection(await this.loadIceConfig())
    this.pc = pc
    pc.addTransceiver('video', { direction: 'recvonly' })
    pc.addTransceiver('audio', { direction: 'recvonly' })
    pc.addEventListener('track', (event) => {
      const stream = event.streams[0] || new MediaStream([event.track])
      this.callbacks.onStream?.(stream)
    })
    pc.addEventListener('connectionstatechange', () => {
      if (pc !== this.pc) return
      if (pc.connectionState === 'connected') {
        if (!this.speaking) this.setState('connected')
      } else if (pc.connectionState === 'failed' || pc.connectionState === 'closed') {
        this.setState('error', '数字人视频连接已断开')
      }
    })

    try {
      const offer = await pc.createOffer()
      await pc.setLocalDescription(offer)
      await waitForIceGathering(pc)
      const local = pc.localDescription
      if (!local) throw new Error('浏览器未生成 WebRTC offer')

      const profile = await this.loadActiveProfile(true)
      if (!profile) throw new Error('未读取到当前数字人配置')
      const extra = parseProfileExtra(profile)
      const createPayload: Record<string, unknown> = {
        avatar_id: profile.avatarId,
        model: profile.modelType,
        tts_provider: profile.ttsProvider,
        tts_voice: profile.voiceId,
        // AgentScope 由 HarnessAgent 负责；这里只让 OpenTalking 合成口型与音视频。
        agent_enabled: false,
        knowledge_enabled: false,
        stt_provider: typeof extra.stt_provider === 'string' && extra.stt_provider ? extra.stt_provider : 'sensevoice',
      }
      if (typeof extra.tts_model === 'string' && extra.tts_model) createPayload.tts_model = extra.tts_model
      if (typeof extra.wav2lip_postprocess_mode === 'string' && extra.wav2lip_postprocess_mode) {
        createPayload.wav2lip_postprocess_mode = extra.wav2lip_postprocess_mode
      }
      const created = await this.jsonRequest<{ session_id: string; status: string }>('/sessions', {
        method: 'POST',
        body: JSON.stringify(createPayload),
      })
      if (!created.session_id) throw new Error('OpenTalking 未返回会话标识')
      this.sessionId = created.session_id
      if (created.status === 'queued' || created.status === 'initializing') {
        await this.waitForSessionReady(created.session_id)
      }

      const answer = await this.jsonRequest<{ sdp: string; type?: RTCSdpType }>(
        `/sessions/${encodeURIComponent(created.session_id)}/webrtc/offer`,
        { method: 'POST', body: JSON.stringify({ sdp: local.sdp, type: local.type }) },
      )
      if (!answer.sdp) throw new Error('OpenTalking 未返回有效的 WebRTC answer')
      if (pc !== this.pc) return
      const sdp = rewriteCandidateHosts(answer.sdp, candidateHost())
      await pc.setRemoteDescription({ type: answer.type || 'answer', sdp })
      await this.jsonRequest(`/sessions/${encodeURIComponent(created.session_id)}/start`, {
        method: 'POST',
        body: '{}',
      })
      if (pc !== this.pc) return
      await this.waitForPeerConnected(pc)
      if (pc !== this.pc) return
      this.connectedProfileKey = this.profileKey(profile)
      if (!this.speaking) this.setState('connected')
    } catch (error) {
      this.close(false)
      const message = error instanceof Error ? error.message : String(error)
      this.setState('error', message)
      throw error
    }
  }

  async speak(text: string, _interrupt = true): Promise<void> {
    const content = text.trim()
    if (!content) return
    const profile = await this.loadActiveProfile()
    if (this.connected && profile && this.connectedProfileKey && this.profileKey(profile) !== this.connectedProfileKey) {
      this.close(false)
    }
    await this.connect()
    if (!this.sessionId) throw new Error('数字人会话尚未就绪')
    const token = ++this.pollToken
    const payload: Record<string, unknown> = {
      text: content,
      mode: 'replace',
      voice: profile?.voiceId || undefined,
      tts_provider: profile?.ttsProvider || undefined,
    }
    const extra = parseProfileExtra(profile)
    if (typeof extra.tts_model === 'string' && extra.tts_model) payload.tts_model = extra.tts_model
    await this.jsonRequest(`/sessions/${encodeURIComponent(this.sessionId)}/speak`, {
      method: 'POST',
      body: JSON.stringify(payload),
    })
    if (token !== this.pollToken) return
    this.speaking = true
    this.setState('speaking')
    this.callbacks.onSpeakingChange?.(true)
    await this.pollSpeaking(token)
  }

  private finishSpeaking(token: number): void {
    if (token !== this.pollToken) return
    this.speaking = false
    this.callbacks.onSpeakingChange?.(false)
    if (this.pc && this.pc.connectionState !== 'closed') this.setState('connected')
  }

  private async pollSpeaking(token: number): Promise<void> {
    await delay(250)
    const startedAt = Date.now()
    let sawSpeaking = false
    let idleChecks = 0
    for (let i = 0; i < 800; i += 1) {
      if (token !== this.pollToken || !this.sessionId) return
      let record: SessionRecord
      try {
        record = await this.jsonRequest<SessionRecord>(`/sessions/${encodeURIComponent(this.sessionId)}`)
      } catch {
        this.finishSpeaking(token)
        return
      }
      const state = String(record.state || record.status || '').toLowerCase()
      if (state === 'speaking') {
        sawSpeaking = true
        idleChecks = 0
      } else if (sawSpeaking && ['ready', 'worker_ready', 'created'].includes(state)) {
        idleChecks += 1
        if (idleChecks >= 2) {
          this.finishSpeaking(token)
          return
        }
      } else if (state === 'error' || state === 'closed') {
        this.finishSpeaking(token)
        return
      } else if (!sawSpeaking && Date.now() - startedAt > 30000) {
        this.finishSpeaking(token)
        return
      }
      await delay(300)
    }
    this.finishSpeaking(token)
  }

  async interrupt(): Promise<void> {
    this.pollToken += 1
    this.speaking = false
    const sessionId = this.sessionId
    if (!sessionId || !this.baseUrl) {
      this.callbacks.onSpeakingChange?.(false)
      return
    }
    try {
      await this.jsonRequest(`/sessions/${encodeURIComponent(sessionId)}/interrupt`, {
        method: 'POST',
        body: '{}',
      })
    } catch {
      // 连接已断开时只清理本地播报状态。
    }
    this.callbacks.onSpeakingChange?.(false)
    if (this.pc?.connectionState === 'connected') this.setState('connected')
  }

  close(notify = true): void {
    this.pollToken += 1
    this.speaking = false
    const sessionId = this.sessionId
    if (sessionId && this.baseUrl) {
      void fetch(`${this.baseUrl}/sessions/${encodeURIComponent(sessionId)}`, {
        method: 'DELETE',
        keepalive: true,
      }).catch(() => undefined)
    }
    if (this.pc) {
      try {
        this.pc.close()
      } catch {
        // ignore
      }
    }
    this.pc = null
    this.sessionId = ''
    this.connectedProfileKey = ''
    this.callbacks.onSpeakingChange?.(false)
    if (notify) this.setState('idle')
  }
}
