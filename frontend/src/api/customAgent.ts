import { request } from './request'

export type SubagentMode = 'existing' | 'custom'

export interface SubagentSpec {
  mode?: SubagentMode
  agentId?: number
  name: string
  description?: string
  sysPrompt?: string
  skillNames?: string[]
  mcpNames?: string[]
}

export interface CustomAgent {
  id: number
  name: string
  sysPrompt: string
  skillNames?: string
  mcpNames?: string
  subagents?: string
  outputMode?: 'MARKDOWN' | 'CARD' | 'HTML'
  outputTemplate?: string
  subagent: boolean
  createdAt: string
}

export interface CustomAgentRequest {
  name: string
  sysPrompt: string
  skillNames?: string[]
  mcpNames?: string[]
  subagents?: SubagentSpec[]
  outputMode?: 'MARKDOWN' | 'CARD' | 'HTML'
  outputTemplate?: string
  subagent?: boolean
}

export function listCustomAgents(): Promise<CustomAgent[]> {
  return request.get<CustomAgent[]>('/agents/list')
}

export function createCustomAgent(data: CustomAgentRequest): Promise<CustomAgent> {
  return request.post<CustomAgent>('/agents/add', data)
}

export function updateCustomAgent(id: number, data: CustomAgentRequest): Promise<CustomAgent> {
  return request.put<CustomAgent>(`/agents/update/${id}`, data)
}

export function deleteCustomAgent(id: number): Promise<void> {
  return request.delete<void>(`/agents/remove/${id}`)
}

export function testCustomAgent(id: number, message: string): Promise<{ reply: string }> {
  return request.post<{ reply: string }>(
    `/agents/test/${id}`,
    { message },
    { timeout: 11 * 60 * 1000 },
  )
}
