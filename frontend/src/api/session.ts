import { request } from './request'

export interface PermissionOption {
  id: string
  label: string
}

export function listPermissions(): Promise<PermissionOption[]> {
  return request.get<PermissionOption[]>('/permissions/list')
}

export function createSession(
  permission: string,
  groupId?: string,
): Promise<{ sessionId: string }> {
  return request.post<{ sessionId: string }>('/sessions/create', { groupId, permission })
}

export function deleteSession(sessionId: string): Promise<void> {
  return request.delete<void>(`/sessions/remove/${sessionId}`)
}

export interface SessionMeta {
  sessionId: string
  workspace: string | null
  workspaceName: string | null
  permission: string | null
  planMode: boolean
  goal: string | null
  agentId: number | null
  durableThreadId?: string | null
  durableTurnId?: string | null
}

export function getSessionMeta(
  sessionId: string,
  options?: { silent?: boolean },
): Promise<SessionMeta> {
  return request.get<SessionMeta>(`/sessions/detail/${sessionId}`, { silent: options?.silent })
}

export function updatePermission(sessionId: string, permission: string): Promise<SessionMeta> {
  return request.put<SessionMeta>(`/sessions/permission/${sessionId}`, { permission })
}

export function updatePlanMode(sessionId: string, planMode: boolean): Promise<SessionMeta> {
  return request.put<SessionMeta>(`/sessions/plan-mode/${sessionId}`, { planMode })
}

export function updateGoal(sessionId: string, goal: string): Promise<SessionMeta> {
  return request.put<SessionMeta>(`/sessions/goal/${sessionId}`, { goal })
}

export function updateAgent(sessionId: string, agentId: number | null): Promise<SessionMeta> {
  return request.put<SessionMeta>(`/sessions/agent/${sessionId}`, { agentId })
}

export function updatePinned(sessionId: string, pinned: boolean): Promise<void> {
  return request.put<void>(`/sessions/pin/${sessionId}`, { pinned })
}

export function updateArchived(sessionId: string, archived: boolean): Promise<void> {
  return request.put<void>(`/sessions/archive/${sessionId}`, { archived })
}

export function updateSessionTitle(sessionId: string, title: string): Promise<void> {
  return request.put<void>(`/sessions/rename/${sessionId}`, { title })
}

export function updateSessionGroup(sessionId: string, groupId: string | null): Promise<void> {
  return request.put<void>(`/sessions/group/${sessionId}`, { groupId })
}
