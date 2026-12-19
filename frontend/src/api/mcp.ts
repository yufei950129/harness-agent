import { request } from './request'

export interface McpServer {
  id: number
  name: string
  transport: string
  command?: string
  args?: string
  url?: string
  headers?: Record<string, string>
  enableTools?: string
  enabled: boolean
  defaultTool: boolean
}

export interface McpTool {
  name: string
  title?: string
  description?: string
}

export interface McpTestResult {
  ok: boolean
  serverName: string
  toolCount: number
  tools: McpTool[]
  message: string
  latencyMs: number
}

export function listMcpServers(): Promise<McpServer[]> {
  return request.get<McpServer[]>('/mcp/servers/list')
}

export function addMcpServer(data: Partial<McpServer>): Promise<McpServer> {
  return request.post<McpServer>('/mcp/servers/add', data)
}

export function updateMcpServer(
  id: number,
  data: Partial<McpServer>,
): Promise<McpServer> {
  return request.put<McpServer>(`/mcp/servers/update/${id}`, data)
}

export function testMcpServer(data: Partial<McpServer>): Promise<McpTestResult> {
  return request.post<McpTestResult>('/mcp/test/connection', data, {
    timeout: 35000,
    silent: true,
  })
}

export function setMcpServerEnabled(id: number, enabled: boolean): Promise<McpServer> {
  return request.put<McpServer>(`/mcp/servers/enabled/${id}`, { enabled })
}

export function setMcpServerDefaultTool(
  id: number,
  defaultTool: boolean,
): Promise<McpServer> {
  return request.put<McpServer>(`/mcp/servers/default-tool/${id}`, { defaultTool })
}

export function getMcpServerTools(id: number): Promise<McpTestResult> {
  return request.post<McpTestResult>(
    `/mcp/servers/tools/${id}`,
    undefined,
    {
      timeout: 35000,
      silent: true,
    },
  )
}

export function deleteMcpServer(id: number): Promise<void> {
  return request.delete<void>(`/mcp/servers/remove/${id}`)
}
