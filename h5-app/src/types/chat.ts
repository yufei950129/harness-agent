import type { FileChange } from '@/api/change'
import type { KnowledgeCitation } from '@/api/knowledgeBase'
import type { ProcessTimelineEntry } from '@/utils/processTimeline'

export interface ChatAttachment {
  attachmentId?: string
  name: string
  size: number
  mimeType?: string
  relativePath?: string
  preview?: string
}

export interface PendingAttachment {
  file: File
  preview: string
  key: string
}

export interface ChatMessage {
  id: string
  role: 'user' | 'assistant'
  content: string
  image?: string
  attachments?: ChatAttachment[]
  timestamp: number
  durationMs?: number
  thinkingExpanded?: boolean
  timeline?: ProcessTimelineEntry[]
  citations?: KnowledgeCitation[]
  artifacts?: FileChange[]
  editedFiles?: FileChange[]
  error?: boolean
  feedback?: 'up' | 'down'
}

export interface ArtifactViewerState {
  artifact: FileChange
  title: string
  kind: 'loading' | 'image' | 'video' | 'pdf' | 'html' | 'markdown' | 'text' | 'collabora' | 'none'
  url?: string
  html?: string
  text?: string
  error?: string
  frameName?: string
  submitted?: boolean
}

export interface CitationViewerState {
  citation: KnowledgeCitation
  loading: boolean
  error: string
  chunks: Array<{ chunkIndex: number; sourceName: string; content: string }>
}
