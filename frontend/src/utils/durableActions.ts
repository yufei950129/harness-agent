export type DurableActionKind =
  | 'submit'
  | 'steer'
  | 'cancel'
  | 'pause'
  | 'resume'
  | 'approve'
  | 'tool'
  | 'signal'
  | 'inject'
  | 'withdraw'
  | 'respond'

interface PendingAction {
  requestId: string
  fingerprint: string
  createdAt: number
}

const PREFIX = 'harness-durable-action'
const MAX_AGE = 24 * 60 * 60 * 1000

export function beginDurableAction(
  sessionId: string,
  kind: DurableActionKind,
  fingerprint: string,
): string {
  const key = actionKey(sessionId, kind, fingerprint)
  const existing = read(key)
  if (
    existing &&
    existing.fingerprint === fingerprint &&
    Date.now() - existing.createdAt < MAX_AGE
  ) {
    return existing.requestId
  }
  const requestId = newRequestId()
  write(key, { requestId, fingerprint, createdAt: Date.now() })
  return requestId
}

export function completeDurableAction(
  sessionId: string,
  kind: DurableActionKind,
  fingerprint: string,
  requestId: string,
) {
  const key = actionKey(sessionId, kind, fingerprint)
  const existing = read(key)
  if (existing?.requestId === requestId) localStorage.removeItem(key)
}

function actionKey(sessionId: string, kind: DurableActionKind, fingerprint: string) {
  return `${PREFIX}:${sessionId}:${kind}:${hash(fingerprint)}`
}

function read(key: string): PendingAction | null {
  try {
    const value = JSON.parse(localStorage.getItem(key) || 'null') as PendingAction | null
    return value?.requestId ? value : null
  } catch {
    return null
  }
}

function write(key: string, value: PendingAction) {
  localStorage.setItem(key, JSON.stringify(value))
}

function newRequestId() {
  return globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function hash(value: string) {
  let result = 2166136261
  for (let index = 0; index < value.length; index += 1) {
    result ^= value.charCodeAt(index)
    result = Math.imul(result, 16777619)
  }
  return (result >>> 0).toString(36)
}
