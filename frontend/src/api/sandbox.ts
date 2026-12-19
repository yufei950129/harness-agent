import { request } from './request'

export interface SandboxInfo {
  type: string
  enabled: boolean
  image?: string
  workspaceRoot?: string
  network?: string
  memoryMb?: number
  cpuCount?: number
  isolationScope?: string
}

export function getSandboxInfo(): Promise<SandboxInfo> {
  return request.get<SandboxInfo>('/sandbox/info')
}
