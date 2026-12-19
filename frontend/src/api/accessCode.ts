import { request } from './request'

export interface ArchitectureAccessCode {
  id: number
  code: string
  label: string
  enabled: boolean
  usedCount: number
  createdBy?: string | null
  createdAt?: string | null
  lastUsedAt?: string | null
}

export interface ArchitectureVerifyResult {
  valid: boolean
  message?: string | null
  html?: string | null
}

export function listArchitectureAccessCodes(): Promise<ArchitectureAccessCode[]> {
  return request.get<ArchitectureAccessCode[]>('/system/access-codes/list')
}

export function createArchitectureAccessCode(
  label: string,
): Promise<ArchitectureAccessCode> {
  return request.post<ArchitectureAccessCode>('/system/access-codes/add', { label })
}

export function setArchitectureAccessCodeEnabled(
  id: number,
  enabled: boolean,
): Promise<ArchitectureAccessCode> {
  return request.put<ArchitectureAccessCode>(`/system/access-codes/${id}/enabled`, {
    enabled,
  })
}

export function deleteArchitectureAccessCode(id: number): Promise<void> {
  return request.delete<void>(`/system/access-codes/${id}`)
}

export function verifyArchitectureAccessCode(
  code: string,
): Promise<ArchitectureVerifyResult> {
  return request.post<ArchitectureVerifyResult>(
    '/architecture/verify',
    { code },
    { silent: true },
  )
}
