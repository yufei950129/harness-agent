import { request } from './request'

const root = '/system/digital-humans'

export interface DigitalHumanProfile {
  id?: number
  name: string
  description: string
  avatarId: string
  modelType: string
  ttsProvider: string
  voiceId: string
  voiceName: string
  voiceRate: number
  voicePitch: number
  voiceVolume: number
  extraConfig: string
  enabled: boolean
  defaultProfile?: boolean
  sortOrder: number
  createdBy?: string
  updatedBy?: string
  createdAt?: string
  updatedAt?: string
}

export type DigitalHumanProfileInput = Omit<
  DigitalHumanProfile,
  'id' | 'defaultProfile' | 'createdBy' | 'updatedBy' | 'createdAt' | 'updatedAt'
>

export interface DigitalHumanRuntimeStatus {
  available: boolean
  baseUrl: string
  message: string
  engine: string
  model: string
  defaultAvatarId: string
  activeSessions: number
  models: string[]
  ttsProviders?: string[]
}

export interface DigitalHumanVoicePreset {
  id: string
  name: string
  gender: string
  locale: string
  description: string
  tags: string[]
  provider?: string
}

export interface DigitalHumanVoiceCatalog {
  engine: string
  defaultVoice: string
  voices: DigitalHumanVoicePreset[]
  supportsRate: boolean
  supportsPitch: boolean
  supportsVolume: boolean
  supportsPreview: boolean
}

export interface DigitalHumanAvatar {
  avatarId: string
  name: string
  description: string
  modelType: string
  status: string
  createdAt: string
  updatedAt: string
  custom: boolean
  hasPreviewVideo: boolean
  personMode: 'single' | 'double' | string
  width: number
  height: number
}

export interface DigitalHumanAvatarCreateInput {
  videoFile: File
  name: string
  baseAvatarId?: string
  modelType: string
  personMode: 'single' | 'double'
  removeBackground?: boolean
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

export function listDigitalHumanProfiles(): Promise<DigitalHumanProfile[]> {
  return request.get<DigitalHumanProfile[]>(`${root}/profiles`)
}

export function createDigitalHumanProfile(
  input: DigitalHumanProfileInput,
): Promise<DigitalHumanProfile> {
  return request.post<DigitalHumanProfile>(`${root}/profiles`, input)
}

export function updateDigitalHumanProfile(
  id: number,
  input: DigitalHumanProfileInput,
): Promise<DigitalHumanProfile> {
  return request.put<DigitalHumanProfile>(`${root}/profiles/${id}`, input)
}

export function deleteDigitalHumanProfile(id: number): Promise<void> {
  return request.delete<void>(`${root}/profiles/${id}`)
}

export function setDefaultDigitalHumanProfile(id: number): Promise<DigitalHumanProfile> {
  return request.put<DigitalHumanProfile>(`${root}/profiles/${id}/default`)
}

export function getDigitalHumanRuntimeStatus(): Promise<DigitalHumanRuntimeStatus> {
  return request.get<DigitalHumanRuntimeStatus>(`${root}/status`, { silent: true, timeout: 30000 })
}

export function getDigitalHumanVoices(): Promise<DigitalHumanVoiceCatalog> {
  return request.get<DigitalHumanVoiceCatalog>(`${root}/voices`, { timeout: 30000 })
}

export function previewDigitalHumanVoice(input: {
  voiceId: string
  text: string
  ttsProvider: string
}): Promise<Blob> {
  return request.post<Blob>(`${root}/voices/preview`, input, {
    responseType: 'blob',
    timeout: 60000,
  })
}

export interface DigitalHumanVoiceCloneInput {
  audio: File
  provider: string
  targetModel: string
  displayLabel: string
  promptText?: string
}

export interface DigitalHumanVoiceCloneResult {
  entryId: number
  voiceId: string
  provider: string
  targetModel: string
  displayLabel: string
}

export function cloneDigitalHumanVoice(
  input: DigitalHumanVoiceCloneInput,
): Promise<DigitalHumanVoiceCloneResult> {
  const form = new FormData()
  form.append('audio', input.audio)
  form.append('provider', input.provider)
  form.append('targetModel', input.targetModel)
  form.append('displayLabel', input.displayLabel)
  if (input.promptText) form.append('promptText', input.promptText)
  return request.post<DigitalHumanVoiceCloneResult>(`${root}/voices/clone`, form, {
    timeout: 180000,
  })
}

export function listDigitalHumanAvatars(): Promise<DigitalHumanAvatar[]> {
  return request.get<DigitalHumanAvatar[]>(`${root}/avatars`, { timeout: 30000 })
}

export function createDigitalHumanAvatar(
  input: DigitalHumanAvatarCreateInput,
): Promise<{ avatarId: string; taskId: string }> {
  const form = new FormData()
  form.append('videoFile', input.videoFile)
  form.append('name', input.name)
  if (input.baseAvatarId) form.append('baseAvatarId', input.baseAvatarId)
  form.append('modelType', input.modelType)
  form.append('personMode', input.personMode)
  form.append('removeBackground', String(Boolean(input.removeBackground)))
  return request.post<{ avatarId: string; taskId: string }>(`${root}/avatars`, form, {
    timeout: 180000,
  })
}

export function updateDigitalHumanAvatar(
  avatarId: string,
  input: { personMode: 'single' | 'double' },
): Promise<void> {
  return request.put<void>(`${root}/avatars/${encodeURIComponent(avatarId)}`, input)
}

export function deleteDigitalHumanAvatar(avatarId: string): Promise<void> {
  return request.delete<void>(`${root}/avatars/${encodeURIComponent(avatarId)}`)
}

export function getDigitalHumanAvatarThumbnail(avatarId: string): Promise<Blob> {
  return request.get<Blob>(`${root}/avatars/${encodeURIComponent(avatarId)}/thumbnail`, {
    params: { t: Date.now() },
    responseType: 'blob',
    silent: true,
    timeout: 30000,
  })
}

export function getActiveDigitalHumanProfile(): Promise<ActiveDigitalHumanProfile> {
  return request.get<ActiveDigitalHumanProfile>('/digital-human/active', {
    silent: true,
  })
}
