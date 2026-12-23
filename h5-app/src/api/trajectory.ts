import { request } from './request'

/** 后端 TrajectoryRecord 的 JSON 结构 */
export interface TrajectoryRecord {
  seq: number
  timestamp: number
  sessionId: string
  source: string
  type: string
  data: Record<string, unknown>
}

export interface HarnessMode {
  id: string
  description: string
}

export interface SessionSummary {
  sessionId: string
  title: string
  updatedAt: number
  messageCount: number
  workspace?: string | null
  workspaceName?: string | null
  permission?: string | null
  pinned?: boolean
  archived?: boolean
}

export function listSessions(): Promise<SessionSummary[]> {
  return request.get<SessionSummary[]>('/sessions/list')
}

export function getTrajectory(sessionId: string): Promise<TrajectoryRecord[]> {
  return request.get<TrajectoryRecord[]>(`/trajectory/detail/${sessionId}`)
}

export function forkSession(
  sessionId: string,
  newSessionId: string,
): Promise<TrajectoryRecord[]> {
  return request.post<TrajectoryRecord[]>(`/trajectory/fork/${sessionId}`, {
    newSessionId,
  })
}

export function listModes(): Promise<HarnessMode[]> {
  return request.get<HarnessMode[]>('/modes/list')
}
