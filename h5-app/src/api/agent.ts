import { fetchEventSource } from '@microsoft/fetch-event-source'
import { NGROK_SKIP_BROWSER_WARNING_HEADERS } from './httpHeaders'

const BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api'

/** 后端 AgentEvent 序列化后的 JSON 结构（部分字段） */
export interface AgentEventData {
  type: string
  id?: string
  eventId?: string
  cursor?: string
  turnId?: string
  threadId?: string
  messageId?: string
  blockId?: string
  toolCallId?: string
  toolName?: string
  status?: string
  error?: string
  createdAt?: string
  replyId?: string
  delta?: string
  text?: string
  toolCallName?: string
  name?: string
  message?: string
  result?: unknown
  usage?: unknown
  [key: string]: unknown
}

export interface StreamHandlers {
  onEvent?: (event: string, data: AgentEventData) => void
  onDelta?: (delta: string) => void
  onThinkingStart?: () => void
  onThinkingDelta?: (delta: string) => void
  onThinkingEnd?: () => void
  onTextStart?: () => void
  onTextEnd?: () => void
  onToolCall?: (toolName: string) => void
  onToolEnd?: () => void
  onConfirm?: (data: AgentEventData) => void
  onMessageCompleted?: (data: AgentEventData) => void
  onCursor?: (cursor: string) => void
  onDone?: (data: AgentEventData) => void
  onError?: (error: unknown) => void
}

export interface ChatStreamOptions {
  message: string
  displayText?: string
  sessionId?: string
  images?: string[]
  attachments?: Array<{
    attachmentId: string
    name: string
    mimeType: string
    size: number
    relativePath: string
  }>
  /** 可选知识库；为空时完全不执行知识库检索。 */
  knowledgeBaseId?: number
  /** 同一次用户请求重试时必须复用。 */
  requestId?: string
  /** 最近一次 committed SSE cursor。 */
  cursor?: string
  /** 跨重连共享的 eventId 集合，用于预览事件去重。 */
  seenEventIds?: Set<string>
  handlers: StreamHandlers
  signal?: AbortSignal
}

export interface FollowDurableOptions {
  sessionId: string
  threadId: string
  turnId: string
  cursor?: string
  seenEventIds?: Set<string>
  handlers: StreamHandlers
  signal?: AbortSignal
}

function dispatchStreamMessage(
  ev: { event: string; data: string; id?: string },
  handlers: StreamHandlers,
  seenEventIds?: Set<string>,
) {
  let data: AgentEventData
  try {
    data = JSON.parse(ev.data) as AgentEventData
  } catch {
    return
  }

  if (ev.id) handlers.onCursor?.(ev.id)
  const isDelta =
    data.type?.endsWith('_DELTA') === true ||
    ev.event.endsWith('DeltaEvent')
  if (!isDelta && data.eventId && seenEventIds) {
    if (seenEventIds.has(data.eventId)) return
    seenEventIds.add(data.eventId)
  }

  handlers.onEvent?.(ev.event, data)

  switch (ev.event) {
    case 'textBlockStartEvent':
      handlers.onTextStart?.()
      break
    case 'textBlockDeltaEvent':
      if (data.delta) handlers.onDelta?.(data.delta)
      break
    case 'textBlockEndEvent':
      handlers.onTextEnd?.()
      break
    case 'toolCallStartEvent':
      handlers.onToolCall?.(data.toolCallName ?? data.toolName ?? data.name ?? '工具')
      break
    case 'toolCallEndEvent':
    case 'toolResultEndEvent':
      handlers.onToolEnd?.()
      break
    case 'confirmEvent':
      handlers.onConfirm?.(data)
      break
    case 'durableEvent':
      switch (data.type) {
        case 'MESSAGE_DELTA':
          if (data.delta) handlers.onDelta?.(data.delta)
          else if (data.text) handlers.onDelta?.(data.text)
          break
        case 'THINKING_DELTA':
          if (data.delta) handlers.onThinkingDelta?.(data.delta)
          else if (data.text) handlers.onThinkingDelta?.(data.text)
          break
        case 'MESSAGE_STARTED':
          handlers.onTextStart?.()
          break
        case 'MESSAGE_COMPLETED':
          handlers.onMessageCompleted?.(data)
          handlers.onTextEnd?.()
          break
        case 'TOOL_UPDATED':
          if (data.status === 'REQUESTED' || data.status === 'RUNNING' || data.status === 'WAITING') {
            handlers.onToolCall?.(data.toolName ?? '工具')
          } else if (
            data.status === 'SUCCEEDED' ||
            data.status === 'FAILED' ||
            data.status === 'DENIED' ||
            data.status === 'CANCELLED'
          ) {
            handlers.onToolEnd?.()
          }
          break
        case 'TURN_FAILED':
          handlers.onError?.(new Error(data.error || 'Durable turn failed'))
          break
        case 'TURN_SUCCEEDED':
        case 'TURN_CANCELLED':
          handlers.onDone?.(data)
          break
        default:
          break
      }
      break
    case 'streamErrorEvent':
      handlers.onError?.(new Error(data.message || '模型服务调用失败，请稍后重试'))
      break
    case 'agentEvent':
      if (data.type === 'THINKING_BLOCK_START') {
        handlers.onThinkingStart?.()
      } else if (data.type === 'THINKING_BLOCK_DELTA') {
        if (data.delta) handlers.onThinkingDelta?.(data.delta)
      } else if (data.type === 'THINKING_BLOCK_END') {
        handlers.onThinkingEnd?.()
      } else if (data.type === 'AGENT_END') {
        handlers.onDone?.(data)
      }
      break
    default:
      break
  }
}

/** 调用 POST /api/agent/stream，以 SSE 流式推送 Agent 事件 */
export async function streamAgentChat(options: ChatStreamOptions): Promise<void> {
  const { message, handlers } = options

  await fetchEventSource(`${BASE_URL}/agent/stream`, {
    method: 'POST',
    headers: {
      ...NGROK_SKIP_BROWSER_WARNING_HEADERS,
      'Content-Type': 'application/json',
      Accept: 'text/event-stream',
      Authorization: `Bearer ${localStorage.getItem('h5_token') || ''}`,
    },
    body: JSON.stringify({
      message,
      displayText: options.displayText || message,
      sessionId: options.sessionId || 'default-session',
      images: options.images || [],
      attachments: options.attachments || [],
      knowledgeBaseId: options.knowledgeBaseId || null,
      requestId: options.requestId,
      cursor: options.cursor,
    }),
    signal: options.signal,
    openWhenHidden: true,
    async onopen(response) {
      if (response.ok && response.headers.get('content-type')?.includes('text/event-stream')) {
        return
      }
      throw new Error(`连接失败：HTTP ${response.status}`)
    },
    onmessage(ev) {
      dispatchStreamMessage(ev, handlers, options.seenEventIds)
    },
    onerror(err) {
      handlers.onError?.(err)
      throw err
    },
  })
}

/** 接回一个已存在的 Durable Turn，不提交新消息。 */
export async function followDurableTurn(options: FollowDurableOptions): Promise<void> {
  const query = new URLSearchParams({
    sessionId: options.sessionId,
    threadId: options.threadId,
    turnId: options.turnId,
  })
  if (options.cursor) query.set('cursor', options.cursor)
  await fetchEventSource(`${BASE_URL}/agent/durable/follow?${query.toString()}`, {
    method: 'GET',
    headers: {
      ...NGROK_SKIP_BROWSER_WARNING_HEADERS,
      Accept: 'text/event-stream',
      Authorization: `Bearer ${localStorage.getItem('h5_token') || ''}`,
    },
    signal: options.signal,
    openWhenHidden: true,
    async onopen(response) {
      if (response.ok && response.headers.get('content-type')?.includes('text/event-stream')) {
        return
      }
      throw new Error(`连接失败：HTTP ${response.status}`)
    },
    onmessage(ev) {
      dispatchStreamMessage(ev, options.handlers, options.seenEventIds)
    },
    onerror(err) {
      options.handlers.onError?.(err)
      throw err
    },
  })
}
