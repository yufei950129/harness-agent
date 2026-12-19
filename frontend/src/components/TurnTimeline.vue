<script setup lang="ts">
import { computed } from 'vue'
import ThinkingActivityGroup from '@/components/ThinkingActivityGroup.vue'
import ToolActivityGroup from '@/components/ToolActivityGroup.vue'
import type { ProcessTimelineEntry } from '@/utils/processTimeline'

const props = defineProps<{
  entries: ProcessTimelineEntry[]
  active?: boolean
  /** 当前已有尚未并入时间线的可见文本，它是工具组之后的自然边界。 */
  hasVisibleText?: boolean
  userOpenedKeys?: string[]
}>()

const emit = defineEmits<{
  (event: 'user-open-change', key: string, open: boolean): void
}>()

type ToolSegment = {
  type: 'tools'
  key: string
  tools: ProcessTimelineEntry[]
  summary: string
}

type ThinkingSegment = {
  type: 'thinking'
  key: string
  entry: ProcessTimelineEntry
}

type DisplaySegment =
  | { type: 'text'; key: string; text: string }
  | ThinkingSegment
  | ToolSegment

/** Codex 风格的一行活动摘要，使用面向结果的短句。 */
function activityPhrase(toolName?: string) {
  const name = (toolName ?? '').toLowerCase()
  if (name.includes('exec') || name.includes('shell') || name.includes('bash')) return '运行了命令'
  if (name.includes('write') || name.includes('edit') || name.includes('replace') || name.includes('patch')) {
    return '编辑了文件'
  }
  if (name.includes('read') || name.includes('list') || name.includes('glob') || name.includes('grep')) {
    return '阅读了文件'
  }
  if (name.includes('web') || name.includes('fetch') || name.includes('http')) return '搜索了网页'
  if (name.includes('agent') || name.includes('subagent')) return '委派了任务'
  return '使用了工具'
}

/** 相邻工具合并成一个活动摘要；文本说明把前后两组动作自然分段。 */
const segments = computed<DisplaySegment[]>(() => {
  const result: DisplaySegment[] = []
  for (const entry of props.entries) {
    if (entry.kind === 'model') continue
    if (entry.kind === 'thinking') {
      if (entry.text?.trim()) {
        result.push({ type: 'thinking', key: `thinking:${entry.id}`, entry })
      }
      continue
    }
    if (entry.kind === 'text') {
      if (entry.text?.trim()) result.push({ type: 'text', key: `text:${entry.id}`, text: entry.text })
      continue
    }
    let group = result[result.length - 1]
    if (!group || group.type !== 'tools') {
      group = {
        type: 'tools',
        key: `tools:${entry.id}`,
        tools: [],
        summary: '',
      }
      result.push(group)
    }
    group.tools.push(entry)
  }
  for (const segment of result) {
    if (segment.type !== 'tools') continue
    segment.summary = [...new Set(segment.tools.map((entry) => activityPhrase(entry.toolName)))].join('')
  }
  return result
})

</script>

<template>
  <div class="turn-timeline">
    <template v-for="(segment, index) in segments" :key="segment.key">
      <div v-if="segment.type === 'text'" class="timeline-commentary">
        {{ segment.text }}
      </div>
      <ThinkingActivityGroup
        v-else-if="segment.type === 'thinking'"
        :entry="segment.entry"
        :active="active && !hasVisibleText && index === segments.length - 1"
        :user-opened="userOpenedKeys?.includes(segment.key)"
        @user-state-change="emit('user-open-change', segment.key, $event)"
      />
      <ToolActivityGroup
        v-else
        :tools="segment.tools"
        :summary="segment.summary"
        :active="active"
        :complete="!active || hasVisibleText || index < segments.length - 1"
        :user-opened="userOpenedKeys?.includes(segment.key)"
        @user-state-change="emit('user-open-change', segment.key, $event)"
      />
    </template>
  </div>
</template>

<style scoped>
.turn-timeline {
  display: flex;
  width: 100%;
  flex-direction: column;
  gap: 10px;
}

.timeline-commentary {
  color: var(--text-1);
  font-size: 15px;
  line-height: 1.7;
  letter-spacing: 0.005em;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

</style>
