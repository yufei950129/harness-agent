import { request } from './request'

export interface FileChange {
  seq: number
  timestamp: number
  path: string
  diff: string
  added: number
  removed: number
  artifactId?: string
  sizeBytes?: number
  sha256?: string
}

export function listChanges(sessionId: string): Promise<FileChange[]> {
  return request.get<FileChange[]>(`/changes/list/${sessionId}`)
}
