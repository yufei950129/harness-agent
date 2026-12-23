import service, { request } from './request'

export type MyDocumentSource = 'AGENT' | 'LOCAL_UPLOAD'

export interface MyDocument {
  id: string
  name: string
  contentType: string
  source: MyDocumentSource
  sizeBytes: number
  sha256?: string
  sourceSessionId?: string
  sourceArtifactId?: string
  createdAt: string
  updatedAt: string
}

export interface MyDocumentPage {
  items: MyDocument[]
  total: number
  page: number
  size: number
  totalPages: number
}

export function saveArtifactToMyDocuments(
  sessionId: string,
  artifactId: string,
): Promise<MyDocument> {
  return request.post<MyDocument>('/my-documents/from-artifact', {
    sessionId,
    artifactId,
  })
}

export function listMyDocuments(
  page: number,
  size: number,
  keyword = '',
  source = '',
): Promise<MyDocumentPage> {
  return request.get<MyDocumentPage>('/my-documents', {
    params: {
      page,
      size,
      ...(keyword.trim() ? { keyword: keyword.trim() } : {}),
      ...(source ? { source } : {}),
    },
  })
}

export function uploadMyDocument(file: File): Promise<MyDocument> {
  const form = new FormData()
  form.append('file', file)
  return request.post<MyDocument>('/my-documents/upload', form, {
    timeout: 180000,
  })
}

export function getMyDocument(id: string): Promise<MyDocument> {
  return request.get<MyDocument>(`/my-documents/${encodeURIComponent(id)}`)
}

export async function fetchMyDocumentBlob(id: string): Promise<Blob> {
  return request.get<Blob>(`/my-documents/${encodeURIComponent(id)}/content`, {
    responseType: 'blob',
    timeout: 180000,
  })
}

export function deleteMyDocument(id: string): Promise<void> {
  return request.delete<void>(`/my-documents/${encodeURIComponent(id)}`)
}

export async function downloadMyDocument(
  id: string,
  fileName: string,
): Promise<void> {
  const response = await service.get(`/my-documents/${encodeURIComponent(id)}/download`, {
    responseType: 'blob',
    timeout: 180000,
  })
  const objectUrl = URL.createObjectURL(response.data as Blob)
  const link = document.createElement('a')
  link.href = objectUrl
  link.download = fileName || 'download'
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(objectUrl)
}
