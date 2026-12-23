import service, { request } from './request'

export interface WorkspaceFile {
  name: string
  rel: string
  path: string
}

export function listSessionFiles(
  sessionId: string,
  q?: string,
): Promise<WorkspaceFile[]> {
  return request.get<WorkspaceFile[]>(`/sessions/${sessionId}/files/list`, {
    params: q ? { q } : undefined,
  })
}

export function artifactContentPath(sessionId: string, artifactId: string): string {
  return `/sessions/${sessionId}/artifacts/content/${artifactId}`
}

export function artifactPreviewPath(sessionId: string, artifactId: string): string {
  return `/sessions/${sessionId}/artifacts/preview/${artifactId}`
}

export function artifactDownloadPath(sessionId: string, artifactId: string): string {
  return `/sessions/${sessionId}/artifacts/download/${artifactId}`
}

export async function downloadArtifact(
  sessionId: string,
  artifactId: string,
  fileName: string,
): Promise<void> {
  const response = await service.get(artifactDownloadPath(sessionId, artifactId), {
    responseType: 'blob',
  })
  const blob = response.data as Blob
  const objectUrl = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = objectUrl
  link.download = fileName || 'download'
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(objectUrl)
}
