import { request } from './request'

export interface SystemPromptConfig {
  prompt: string
  defaultPrompt: string
}

export function getSystemPrompt(): Promise<SystemPromptConfig> {
  return request.get<SystemPromptConfig>('/system-prompt/get')
}

export function updateSystemPrompt(prompt: string): Promise<{ prompt: string }> {
  return request.put<{ prompt: string }>('/system-prompt/update', { prompt })
}
