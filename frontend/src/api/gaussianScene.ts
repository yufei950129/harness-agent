import { request } from './request'

export type GaussianSceneStatus = 'DRAFT' | 'PUBLISHED'

export interface GaussianScene {
  id: string
  name: string
  description: string | null
  assetFileName: string
  assetFormat: 'PLY' | 'SPZ' | 'SPLAT' | 'KSPLAT' | string
  assetContentType: string
  assetSizeBytes: number
  assetSha256: string | null
  status: GaussianSceneStatus | string
  enabled: boolean
  agentId: number | null
  digitalHumanProfileId: number | null
  cameraConfig: string | null
  sortOrder: number
  createdBy: string
  updatedBy: string
  createdAt: string
  updatedAt: string
}

export interface GaussianSceneInput {
  name: string
  description: string
  agentId: number | null
  digitalHumanProfileId: number | null
  cameraConfig: string
  enabled: boolean
  sortOrder: number
}

export interface GaussianSceneUploadInput extends GaussianSceneInput {
  file: File
}

export interface GaussianSceneJob {
  id: string
  name: string
  description: string | null
  videoFileName: string
  videoSizeBytes: number
  status: 'QUEUED' | 'RUNNING' | 'SUCCEEDED' | 'FAILED' | 'CANCELED' | string
  stage: string
  progress: number
  message: string | null
  errorMessage: string | null
  sceneId: string | null
  agentId: number | null
  digitalHumanProfileId: number | null
  createdBy: string
  createdAt: string
  startedAt: string | null
  finishedAt: string | null
  updatedAt: string
}

export interface GaussianSceneVideoJobInput extends GaussianSceneInput {
  video: File
}

const ADMIN_ROOT = '/system/gaussian-scenes'

export function listGaussianScenes(keyword = ''): Promise<GaussianScene[]> {
  return request.get<GaussianScene[]>('/gaussian-scenes', {
    params: keyword.trim() ? { keyword: keyword.trim() } : undefined,
  })
}

export function getGaussianScene(id: string): Promise<GaussianScene> {
  return request.get<GaussianScene>(`/gaussian-scenes/${encodeURIComponent(id)}`)
}

export function listAdminGaussianScenes(keyword = ''): Promise<GaussianScene[]> {
  return request.get<GaussianScene[]>(ADMIN_ROOT, {
    params: keyword.trim() ? { keyword: keyword.trim() } : undefined,
  })
}

export function getAdminGaussianScene(id: string): Promise<GaussianScene> {
  return request.get<GaussianScene>(`${ADMIN_ROOT}/${encodeURIComponent(id)}`)
}

export function createGaussianScene(input: GaussianSceneUploadInput): Promise<GaussianScene> {
  const form = new FormData()
  form.append('file', input.file)
  form.append('name', input.name.trim())
  if (input.description.trim()) form.append('description', input.description.trim())
  if (input.agentId) form.append('agentId', String(input.agentId))
  if (input.digitalHumanProfileId) {
    form.append('digitalHumanProfileId', String(input.digitalHumanProfileId))
  }
  if (input.cameraConfig.trim()) form.append('cameraConfig', input.cameraConfig.trim())
  form.append('enabled', String(input.enabled))
  form.append('sortOrder', String(input.sortOrder))
  return request.post<GaussianScene>(ADMIN_ROOT, form, { timeout: 10 * 60 * 1000 })
}

export function updateGaussianScene(
  id: string,
  input: GaussianSceneInput,
): Promise<GaussianScene> {
  return request.put<GaussianScene>(`${ADMIN_ROOT}/${encodeURIComponent(id)}`, input)
}

export function replaceGaussianSceneAsset(id: string, file: File): Promise<GaussianScene> {
  const form = new FormData()
  form.append('file', file)
  return request.put<GaussianScene>(
    `${ADMIN_ROOT}/${encodeURIComponent(id)}/asset`,
    form,
    { timeout: 10 * 60 * 1000 },
  )
}

export function setGaussianScenePublished(
  id: string,
  published: boolean,
): Promise<GaussianScene> {
  return request.put<GaussianScene>(`${ADMIN_ROOT}/${encodeURIComponent(id)}/publish`, {
    published,
  })
}

export function deleteGaussianScene(id: string): Promise<void> {
  return request.delete<void>(`${ADMIN_ROOT}/${encodeURIComponent(id)}`)
}

export function createGaussianSceneVideoJob(
  input: GaussianSceneVideoJobInput,
): Promise<GaussianSceneJob> {
  const form = new FormData()
  form.append('video', input.video)
  form.append('name', input.name.trim())
  if (input.description.trim()) form.append('description', input.description.trim())
  if (input.agentId) form.append('agentId', String(input.agentId))
  if (input.digitalHumanProfileId) {
    form.append('digitalHumanProfileId', String(input.digitalHumanProfileId))
  }
  if (input.cameraConfig.trim()) form.append('cameraConfig', input.cameraConfig.trim())
  form.append('enabled', String(input.enabled))
  form.append('sortOrder', String(input.sortOrder))
  return request.post<GaussianSceneJob>(`${ADMIN_ROOT}/jobs`, form, {
    timeout: 15 * 60 * 1000,
  })
}

export function listGaussianSceneJobs(): Promise<GaussianSceneJob[]> {
  return request.get<GaussianSceneJob[]>(`${ADMIN_ROOT}/jobs`)
}

export function getGaussianSceneJob(id: string): Promise<GaussianSceneJob> {
  return request.get<GaussianSceneJob>(`${ADMIN_ROOT}/jobs/${encodeURIComponent(id)}`)
}

export function cancelGaussianSceneJob(id: string): Promise<GaussianSceneJob> {
  return request.post<GaussianSceneJob>(`${ADMIN_ROOT}/jobs/${encodeURIComponent(id)}/cancel`)
}

export function gaussianSceneAssetUrl(id: string, admin = false): string {
  const apiBase = String(import.meta.env.VITE_API_BASE_URL || '/api').replace(/\/+$/, '')
  const prefix = admin ? '/system' : ''
  return `${apiBase}${prefix}/gaussian-scenes/${encodeURIComponent(id)}/asset`
}
