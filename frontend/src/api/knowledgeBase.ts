import { request } from './request'

export type KnowledgeDocumentStatus = 'PENDING' | 'PROCESSING' | 'READY' | 'FAILED'

export interface KnowledgeBase {
  id: number
  name: string
  description?: string
  ownerName: string
  isPrivate: boolean
  embeddingModel: string
  dimension: number
  documentCount: number
  chunkCount: number
  createdAt: string
  updatedAt: string
}

export interface KnowledgeDocument {
  id: number
  knowledgeBaseId: number
  knowledgeBaseName?: string
  name: string
  mimeType?: string
  sizeBytes: number
  status: KnowledgeDocumentStatus
  enabled: boolean
  chunkCount: number
  errorMessage?: string
  createdAt: string
  updatedAt: string
}

export interface KnowledgeDocumentPage {
  items: KnowledgeDocument[]
  total: number
  page: number
  size: number
}

export interface KnowledgeDocumentChunk {
  chunkIndex: number
  sourceName: string
  content: string
}

/** 回答所依据的知识库文档引用。 */
export interface KnowledgeCitation {
  index: number
  knowledgeBaseId: number
  documentId: number
  documentName: string
  chunkIndex: number
  excerpt: string
  score: number
}

export function listKnowledgeBases(): Promise<KnowledgeBase[]> {
  return request.get<KnowledgeBase[]>('/knowledge-bases/list')
}

export function createKnowledgeBase(
  name: string,
  description?: string,
  isPrivate = true,
): Promise<KnowledgeBase> {
  return request.post<KnowledgeBase>('/knowledge-bases/add', {
    name,
    description,
    isPrivate,
  })
}

export function deleteKnowledgeBase(id: number): Promise<void> {
  return request.delete<void>(`/knowledge-bases/remove/${id}`)
}

export function listKnowledgeDocuments(
  id: number,
  page = 0,
  size = 10,
): Promise<KnowledgeDocumentPage> {
  return request.get<KnowledgeDocumentPage>(`/knowledge-bases/${id}/documents/list`, {
    params: { page, size },
  })
}

export function listAllKnowledgeDocuments(
  page = 0,
  size = 10,
  knowledgeBaseId?: number | null,
  q?: string,
): Promise<KnowledgeDocumentPage> {
  return request.get<KnowledgeDocumentPage>('/knowledge-bases/documents/list', {
    params: {
      page,
      size,
      knowledgeBaseId: knowledgeBaseId ?? undefined,
      q: q?.trim() || undefined,
    },
  })
}

export function uploadKnowledgeDocument(
  id: number,
  file: File,
): Promise<KnowledgeDocument> {
  const form = new FormData()
  form.append('file', file)
  return request.post<KnowledgeDocument>(`/knowledge-bases/${id}/documents/add`, form, {
    timeout: 180000,
  })
}

export function deleteKnowledgeDocument(
  knowledgeBaseId: number,
  documentId: number,
): Promise<void> {
  return request.delete<void>(
    `/knowledge-bases/${knowledgeBaseId}/documents/remove/${documentId}`,
  )
}

export function setKnowledgeDocumentEnabled(
  knowledgeBaseId: number,
  documentId: number,
  enabled: boolean,
): Promise<KnowledgeDocument> {
  return request.put<KnowledgeDocument>(
    `/knowledge-bases/${knowledgeBaseId}/documents/enabled/${documentId}`,
    { enabled },
  )
}

export function reindexKnowledgeDocument(
  knowledgeBaseId: number,
  documentId: number,
): Promise<KnowledgeDocument> {
  return request.post<KnowledgeDocument>(
    `/knowledge-bases/${knowledgeBaseId}/documents/reindex/${documentId}`,
  )
}

export function listKnowledgeDocumentChunks(
  knowledgeBaseId: number,
  documentId: number,
): Promise<KnowledgeDocumentChunk[]> {
  return request.get<KnowledgeDocumentChunk[]>(
    `/knowledge-bases/${knowledgeBaseId}/documents/chunks/${documentId}`,
  )
}

export function knowledgeDocumentContentPath(
  knowledgeBaseId: number,
  documentId: number,
): string {
  return `/knowledge-bases/${knowledgeBaseId}/documents/content/${documentId}`
}

export function knowledgeDocumentPreviewPath(
  knowledgeBaseId: number,
  documentId: number,
): string {
  return `/knowledge-bases/${knowledgeBaseId}/documents/preview/${documentId}`
}

export function knowledgeDocumentDownloadPath(
  knowledgeBaseId: number,
  documentId: number,
): string {
  return `/knowledge-bases/${knowledgeBaseId}/documents/download/${documentId}`
}
