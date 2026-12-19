import { request } from './request'

export interface ScheduledTask {
  id: number
  name: string
  scheduleMode: string
  cronExpression?: string
  intervalSeconds?: number
  zoneId?: string
  prompt: string
  enabled: boolean
  createdAt: string
}

export interface TaskRun {
  id: number
  taskId: number
  runAt: string
  status: string
  resultText?: string
}

export interface TaskRunPage {
  items: TaskRun[]
  total: number
  page: number
  size: number
}

export interface TaskRequest {
  name: string
  scheduleMode: string
  cronExpression?: string
  intervalSeconds?: number
  zoneId?: string
  prompt: string
  enabled: boolean
}

export function listTasks(): Promise<ScheduledTask[]> {
  return request.get<ScheduledTask[]>('/tasks/list')
}

export function createTask(data: TaskRequest): Promise<ScheduledTask> {
  return request.post<ScheduledTask>('/tasks/add', data)
}

export function deleteTask(id: number): Promise<void> {
  return request.delete<void>(`/tasks/remove/${id}`)
}

export function toggleTask(id: number, enabled: boolean): Promise<ScheduledTask> {
  return request.put<ScheduledTask>(`/tasks/enabled/${id}`, { enabled })
}

export function listTaskRuns(
  id: number,
  page = 0,
  size = 8,
): Promise<TaskRunPage> {
  return request.get<TaskRunPage>(`/tasks/runs/${id}`, {
    params: { page, size },
  })
}
