export interface AgentMindMapNode {
  key: string
  name: string
  role: 'main' | 'existing' | 'inline'
  roleLabel: string
  description: string
  skills: string[]
  tools: string[]
  problem?: string
  children: AgentMindMapNode[]
}
