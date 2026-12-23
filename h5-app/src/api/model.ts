import { request } from './request'

export interface ModelConfig {
  provider: string
  modelName: string
  baseUrl: string
}

export interface ModelProviderOption {
  provider: string
  label: string
  needsApiKey: boolean
  models: string[]
}

export interface ModelSettings {
  provider: string
  modelName: string
  baseUrl: string
  compactionModel?: string | null
  apiKey: string
  apiKeyConfigured: boolean
  updatedBy?: string | null
  updatedAt?: string | null
}

export interface UpdateModelSettings {
  provider: string
  modelName: string
  baseUrl: string
  compactionModel?: string
  apiKey?: string
}

export function getModelOptions(): Promise<ModelProviderOption[]> {
  return request.get<ModelProviderOption[]>('/model/options')
}

export function getModelConfig(): Promise<ModelConfig> {
  return request.get<ModelConfig>('/model/config')
}

export function getModelSettings(): Promise<ModelSettings> {
  return request.get<ModelSettings>('/model/settings')
}

export function updateModelSettings(data: UpdateModelSettings): Promise<ModelSettings> {
  return request.put<ModelSettings>('/model/settings', data)
}
