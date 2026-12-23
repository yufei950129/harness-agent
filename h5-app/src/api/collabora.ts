import { request } from './request'

export interface CollaboraConfig {
  enabled: boolean
  editableExtensions: string[]
  maxFileBytes: number
}

export interface CollaboraLaunch {
  enabled: boolean
  actionUrl: string
  wopiSrc: string
  accessToken: string
  accessTokenTtl: number
  fileName: string
  userId: string
  userName: string
  ui: string
  publicOrigin: string
}

export function getCollaboraConfig(): Promise<CollaboraConfig> {
  return request.get<CollaboraConfig>('/collabora/config')
}

export function openCollaboraSession(
  artifactId: string,
  sessionId: string,
): Promise<CollaboraLaunch> {
  return request.post<CollaboraLaunch>(`/collabora/files/${artifactId}/session`, { sessionId })
}

export function openMyDocumentCollaboraSession(
  documentId: string,
): Promise<CollaboraLaunch> {
  return request.post<CollaboraLaunch>(
    `/collabora/my-documents/${encodeURIComponent(documentId)}/session`,
    {},
  )
}

export function openKnowledgeDocumentCollaboraSession(
  knowledgeBaseId: number,
  documentId: number,
): Promise<CollaboraLaunch> {
  return request.post<CollaboraLaunch>(
    `/collabora/knowledge-documents/${knowledgeBaseId}/documents/${documentId}/session`,
    {},
  )
}
