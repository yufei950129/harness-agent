import { request } from './request'

export interface DurableSessionKey {
  namespace: string
  sessionId: string
}

export interface DurableSessionView {
  key: DurableSessionKey
  primaryThreadId: string
  status: 'OPEN' | 'CLOSED'
  metadata: Record<string, unknown>
}

export interface DurableThreadView {
  definition: {
    key: { session: DurableSessionKey; threadId: string }
    binding: { harness: string; definitionVersion: string; stateVersion: string }
  }
  status: 'OPEN' | 'CLOSED'
}

export interface DurableTurnView {
  thread?: unknown
  turnId: string
  status: string
  revision: number
  inputRevision: number
  inputMessageId?: string
  cancellationRequested?: boolean
  output?: unknown
  error?: string
  waiting?: unknown
  recovery?: unknown
  parent?: unknown
}

export interface DurableRunView {
  turnId: string
  runId: string
  requestId: string
  owner: string
  epoch: number
  previousRunId?: string
  status: string
  preparedAt: number
  startedAt?: number
  endedAt?: number
  outcome?: string
  reason?: string
}

export interface DurableStepView {
  turnId: string
  runId: string
  stepId: string
  index: number
  status: string
  phase: string
  resumedFromStepId?: string
  startedAt: number
  endedAt?: number
  reason?: string
}

export interface DurableInteraction {
  threadId: string
  runId?: string
  stepId?: string
  id: string
  requestId: string
  turnId: string
  key: string
  kind: string
  status: string
  automatic: boolean
  call?: unknown
}

export interface DurableTurnBlocker {
  kind: string
  targetId?: string
  readyAt?: number | null
}

export interface DurableCheckpoint {
  position: string
  digest: string
  harness: string
  definitionVersion: string
  stateVersion: string
}

export interface PageResult<T> {
  items: T[]
  cursor?: string
}

const root = '/durable'

export function durableCapabilities(): Promise<unknown> {
  return request.get(`${root}/capabilities`)
}

export function listDurableSessions(cursor?: string, limit = 50): Promise<PageResult<DurableSessionView>> {
  return request.get(`${root}/sessions/list`, { params: { cursor, limit } })
}

export function getDurableSession(sessionId: string): Promise<DurableSessionView> {
  return request.get(`${root}/sessions/detail/${encodeURIComponent(sessionId)}`)
}

export function closeDurableSession(sessionId: string): Promise<DurableSessionView> {
  return request.post(`${root}/sessions/close/${encodeURIComponent(sessionId)}`)
}

export function listDurableThreads(sessionId: string, cursor?: string, limit = 50): Promise<PageResult<DurableThreadView>> {
  return request.get(`${root}/sessions/${encodeURIComponent(sessionId)}/threads/list`, {
    params: { cursor, limit },
  })
}

export function createDurableThread(sessionId: string, threadId: string): Promise<DurableThreadView> {
  return request.post(`${root}/sessions/${encodeURIComponent(sessionId)}/threads/add`, { threadId })
}

export function closeDurableThread(sessionId: string, threadId: string): Promise<DurableThreadView> {
  return request.post(
    `${root}/sessions/${encodeURIComponent(sessionId)}/threads/close/${encodeURIComponent(threadId)}`,
  )
}

export function listDurableTurns(
  sessionId: string,
  threadId: string,
  cursor?: string,
  limit = 50,
): Promise<PageResult<DurableTurnView>> {
  return request.get(
    `${root}/sessions/${encodeURIComponent(sessionId)}/threads/${encodeURIComponent(threadId)}/turns/list`,
    { params: { cursor, limit } },
  )
}

export function submitDurableTurn(
  sessionId: string,
  threadId: string,
  requestId: string,
  text: string,
): Promise<{ turnId: string; requestId: string }> {
  return request.post(
    `${root}/sessions/${encodeURIComponent(sessionId)}` +
      `/threads/${encodeURIComponent(threadId)}/turns/submit`,
    { requestId, text },
  )
}

export function listDurableHistory(
  sessionId: string,
  threadId: string,
  cursor?: string,
  limit = 100,
): Promise<unknown> {
  return request.get(
    `${root}/sessions/${encodeURIComponent(sessionId)}/threads/${encodeURIComponent(threadId)}/history/list`,
    { params: { cursor, limit } },
  )
}

export function getDurableTurn(sessionId: string, threadId: string, turnId: string): Promise<DurableTurnView> {
  return request.get(
    `${root}/sessions/${encodeURIComponent(sessionId)}` +
      `/threads/${encodeURIComponent(threadId)}` +
      `/turns/detail/${encodeURIComponent(turnId)}`,
  )
}

export function getDurableTurnProgress(sessionId: string, threadId: string, turnId: string): Promise<unknown> {
  return request.get(turnPath(sessionId, threadId, turnId) + '/progress')
}

export function getDurableTurnProgressView(
  sessionId: string,
  threadId: string,
  turnId: string,
): Promise<{ blockers?: DurableTurnBlocker[]; leaseHeld?: boolean }> {
  return request.get(turnPath(sessionId, threadId, turnId) + '/progress')
}

export function listDurableRuns(
  sessionId: string,
  threadId: string,
  turnId: string,
  cursor?: string,
  limit = 50,
): Promise<PageResult<DurableRunView>> {
  return request.get(turnPath(sessionId, threadId, turnId) + '/runs/list', {
    params: { cursor, limit },
  })
}

export function listDurableSteps(
  sessionId: string,
  threadId: string,
  turnId: string,
  runId: string,
  cursor?: string,
  limit = 100,
): Promise<PageResult<DurableStepView>> {
  return request.get(
    turnPath(sessionId, threadId, turnId) +
      `/runs/${encodeURIComponent(runId)}/steps/list`,
    { params: { cursor, limit } },
  )
}

export function listDurableInteractions(
  sessionId: string,
  threadId: string,
  turnId: string,
): Promise<DurableInteraction[]> {
  return request.get(turnPath(sessionId, threadId, turnId) + '/interactions/list')
}

export function listDurableEvents(
  sessionId: string,
  params: { threadId?: string; turnId?: string; runId?: string; cursor?: string; limit?: number },
): Promise<unknown> {
  return request.get(`${root}/sessions/${encodeURIComponent(sessionId)}/events/list`, { params })
}

export function listDurableCheckpoints(
  sessionId: string,
  threadId: string,
  after = 0,
  limit = 100,
): Promise<DurableCheckpoint[]> {
  return request.get(
    `${root}/sessions/${encodeURIComponent(sessionId)}/threads/${encodeURIComponent(threadId)}/checkpoints/list`,
    { params: { after, limit } },
  )
}

export function controlDurableTurn(
  sessionId: string,
  threadId: string,
  turnId: string,
  action: 'cancel' | 'pause' | 'steer' | 'inject' | 'withdraw' | 'respond' | 'resume',
  body: Record<string, unknown>,
  requestId?: string,
  silent = false,
): Promise<unknown> {
  return request.post(
    turnPath(sessionId, threadId, turnId) + `/control/${action}`,
    {
      requestId: requestId || crypto.randomUUID(),
      ...body,
    },
    { silent },
  )
}

export function respondDurableTool(
  sessionId: string,
  threadId: string,
  turnId: string,
  interactionId: string,
  requestId: string,
  error: boolean,
  text: string,
  silent = false,
): Promise<unknown> {
  return request.post(
    turnPath(sessionId, threadId, turnId) + '/control/respond-tool',
    {
      requestId,
      interactionId,
      error,
      text,
    },
    { silent },
  )
}

export function signalDurableTurn(
  sessionId: string,
  threadId: string,
  turnId: string,
  requestId: string,
  key: string,
  value: unknown,
): Promise<unknown> {
  return request.post(turnPath(sessionId, threadId, turnId) + '/control/signal', {
    requestId,
    key,
    value,
  })
}

export function reconcileDurableCancelledTool(
  sessionId: string,
  threadId: string,
  turnId: string,
  requestId: string,
  callId: string,
  text: string,
  evidenceRef: string,
): Promise<unknown> {
  return request.post(turnPath(sessionId, threadId, turnId) + '/control/reconcile-tool', {
    requestId,
    callId,
    text,
    evidenceRef,
  })
}

export function restoreDurableCheckpoint(
  sessionId: string,
  threadId: string,
  body: Record<string, unknown>,
): Promise<unknown> {
  return request.post(
    `${root}/sessions/${encodeURIComponent(sessionId)}/threads/${encodeURIComponent(threadId)}/checkpoints/restore`,
    { requestId: crypto.randomUUID(), ...body },
  )
}

export function forkDurableThread(
  sessionId: string,
  threadId: string,
  body: Record<string, unknown>,
): Promise<unknown> {
  return request.post(
    `${root}/sessions/${encodeURIComponent(sessionId)}/threads/${encodeURIComponent(threadId)}/checkpoints/fork`,
    { requestId: crypto.randomUUID(), ...body },
  )
}

export function forkDurableSession(
  sessionId: string,
  threadId: string,
  body: Record<string, unknown>,
): Promise<unknown> {
  return request.post(
    `${root}/sessions/${encodeURIComponent(sessionId)}/threads/${encodeURIComponent(threadId)}/checkpoints/fork-session`,
    { requestId: crypto.randomUUID(), ...body },
  )
}

function turnPath(sessionId: string, threadId: string, turnId: string) {
  return (
    `${root}/sessions/${encodeURIComponent(sessionId)}` +
    `/threads/${encodeURIComponent(threadId)}` +
    `/turns/${encodeURIComponent(turnId)}`
  )
}
