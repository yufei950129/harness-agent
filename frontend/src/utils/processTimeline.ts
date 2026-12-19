export type ProcessTimelineKind = 'thinking' | 'text' | 'tool' | 'model'

export type ProcessTimelineStatus = 'running' | 'done' | 'error'

/** 单个 Turn 中按真实发生顺序展示的过程片段。 */
export interface ProcessTimelineEntry {
  id: string | number
  kind: ProcessTimelineKind
  text?: string
  toolCallId?: string
  toolName?: string
  title?: string
  args?: string
  result?: string
  status?: ProcessTimelineStatus
  note?: string
}

/** 将历史轨迹或后端时间线转换为可安全渲染的条目。 */
export function normalizeProcessTimeline(raw: unknown): ProcessTimelineEntry[] {
  if (!Array.isArray(raw)) return []
  const result: ProcessTimelineEntry[] = []
  for (const value of raw) {
    if (!value || typeof value !== 'object') continue
    const item = value as Record<string, unknown>
    const kind = item.kind
    // 只渲染可回看的过程片段；model 是内部调用统计，不进入用户时间线。
    if (kind !== 'thinking' && kind !== 'text' && kind !== 'tool') continue
    const text = typeof item.text === 'string' ? item.text : undefined
    if ((kind === 'thinking' || kind === 'text') && !text?.trim()) continue
    const rawStatus = item.status
    const status =
      rawStatus === 'running' || rawStatus === 'done' || rawStatus === 'error'
        ? rawStatus
        : undefined
    result.push({
      id: typeof item.id === 'string' || typeof item.id === 'number' ? item.id : result.length + 1,
      kind,
      text,
      toolCallId: typeof item.toolCallId === 'string' ? item.toolCallId : undefined,
      toolName: typeof item.toolName === 'string' ? item.toolName : undefined,
      title: typeof item.title === 'string' ? item.title : undefined,
      args: typeof item.args === 'string' ? item.args : undefined,
      result: typeof item.result === 'string' ? item.result : undefined,
      status,
      note: typeof item.note === 'string' ? item.note : undefined,
    })
  }
  return result
}

/** 将旧版仅有 thinking + steps 的历史记录转换为兼容时间线。 */
export function legacyProcessTimeline(
  thinking: string,
  steps: Array<Record<string, unknown>> | undefined,
): ProcessTimelineEntry[] {
  const result: ProcessTimelineEntry[] = []
  if (thinking.trim()) {
    result.push({
      id: 'legacy-thinking',
      kind: 'thinking',
      text: thinking,
      status: 'done',
    })
  }
  for (const step of steps ?? []) {
    const kind = step.kind
    if (kind !== 'tool') continue
    result.push({
      id: `legacy-${String(step.id ?? result.length + 1)}`,
      kind,
      toolCallId: typeof step.toolCallId === 'string' ? step.toolCallId : undefined,
      toolName: typeof step.toolName === 'string' ? step.toolName : undefined,
      title: typeof step.title === 'string' ? step.title : undefined,
      args: typeof step.args === 'string' ? step.args : undefined,
      result: typeof step.result === 'string' ? step.result : undefined,
      status:
        step.status === 'running' || step.status === 'done' || step.status === 'error'
          ? step.status
          : undefined,
      note: typeof step.note === 'string' ? step.note : undefined,
    })
  }
  return result
}

/** 把工具名翻译为便于阅读的动作标题。 */
export function processToolActionLabel(toolName?: string) {
  const name = (toolName ?? '').toLowerCase()
  if (!name) return '调用工具'
  if (name.includes('request_human_action') || name.includes('human_action')) return '请求人工执行'
  if (name.includes('exec') || name.includes('shell') || name.includes('bash')) return '运行命令'
  if (name.includes('read')) return '读取文件'
  if (name.includes('write') || name.includes('create')) return '写入文件'
  if (name.includes('edit') || name.includes('replace') || name.includes('patch')) return '编辑文件'
  if (name.includes('web_search')) return '联网搜索'
  if (name.includes('fetch') || name.includes('http') || name.includes('web')) return '抓取网页'
  if (name.includes('list') || name.includes('ls') || name.includes('glob')) return '浏览文件'
  if (name.includes('grep') || name.includes('search')) return '搜索内容'
  if (name.includes('memory')) return '检索记忆'
  if (name.includes('subagent') || name.includes('agent')) return '委派子智能体'
  return '调用工具'
}

export function processTimelineIconKind(entry: ProcessTimelineEntry) {
  if (entry.kind === 'model' || entry.kind === 'thinking' || entry.kind === 'text') return 'spark' as const
  const name = (entry.toolName ?? '').toLowerCase()
  if (name.includes('exec') || name.includes('shell') || name.includes('bash')) return 'terminal' as const
  if (name.includes('read') || name.includes('list') || name.includes('glob') || name.includes('grep')) {
    return 'file' as const
  }
  if (name.includes('write') || name.includes('edit') || name.includes('replace') || name.includes('patch')) {
    return 'pencil' as const
  }
  if (name.includes('web') || name.includes('fetch') || name.includes('http')) return 'globe' as const
  if (name.includes('search') || name.includes('grep')) return 'search' as const
  if (name.includes('agent') || name.includes('subagent')) return 'spark' as const
  return 'dot' as const
}
