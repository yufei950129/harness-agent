<script setup lang="ts">
import { computed, reactive, watch } from 'vue'
import {
  processTimelineIconKind,
  processToolActionLabel,
  type ProcessTimelineEntry,
} from '@/utils/processTimeline'

const props = withDefaults(
  defineProps<{
    entries: ProcessTimelineEntry[]
    active?: boolean
    hasVisibleText?: boolean
  }>(),
  { active: false, hasVisibleText: false },
)

type Segment =
  | { type: 'thinking'; key: string; entry: ProcessTimelineEntry }
  | { type: 'text'; key: string; text: string }
  | { type: 'tools'; key: string; tools: ProcessTimelineEntry[]; summary: string }

const touched = reactive<Record<string, boolean>>({})
const userOpen = reactive<Record<string, boolean>>({})

function activityPhrase(toolName?: string) {
  const name = (toolName ?? '').toLowerCase()
  if (!name) return '使用工具'
  if (name.includes('exec') || name.includes('shell') || name.includes('bash')) return '运行命令'
  if (name.includes('write') || name.includes('edit') || name.includes('replace') || name.includes('patch')) return '编辑文件'
  if (name.includes('read') || name.includes('list') || name.includes('glob') || name.includes('grep')) return '阅读文件'
  if (name.includes('web') || name.includes('fetch') || name.includes('http')) return '搜索网页'
  if (name.includes('agent') || name.includes('subagent')) return '委派任务'
  return '调用工具'
}

const segments = computed<Segment[]>(() => {
  const result: Segment[] = []
  for (const entry of props.entries) {
    if (entry.kind === 'model') continue
    if (entry.kind === 'thinking') {
      if (entry.text?.trim()) result.push({ type: 'thinking', key: `thinking:${entry.id}`, entry })
      continue
    }
    if (entry.kind === 'text') {
      if (entry.text?.trim()) result.push({ type: 'text', key: `text:${entry.id}`, text: entry.text })
      continue
    }
    let group = result[result.length - 1]
    if (!group || group.type !== 'tools') {
      group = { type: 'tools', key: `tools:${entry.id}`, tools: [], summary: '' }
      result.push(group)
    }
    group.tools.push(entry)
  }
  for (const segment of result) {
    if (segment.type !== 'tools') continue
    segment.summary = [...new Set(segment.tools.map((entry) => activityPhrase(entry.toolName)))].join('、')
  }
  return result
})

function hasRunningTools(segment: Extract<Segment, { type: 'tools' }>) {
  return segment.tools.some((entry) => entry.status === 'running')
}

function isOpen(segment: Segment, index: number) {
  if (touched[segment.key]) return !!userOpen[segment.key]
  if (segment.type === 'tools') {
    return props.active && !props.hasVisibleText && index === segments.value.length - 1 && hasRunningTools(segment)
  }
  return false
}

function toggle(segment: Segment, index: number) {
  const current = isOpen(segment, index)
  touched[segment.key] = true
  userOpen[segment.key] = !current
}

watch(
  () => props.entries.map((entry) => `${entry.id}:${entry.status ?? ''}`).join('|'),
  () => {
    for (const key of Object.keys(touched)) {
      if (!segments.value.some((segment) => segment.key === key)) {
        delete touched[key]
        delete userOpen[key]
      }
    }
  },
)

function actionTitle(entry: ProcessTimelineEntry) {
  return entry.title?.trim() || processToolActionLabel(entry.toolName)
}

function actionNote(entry: ProcessTimelineEntry) {
  if (entry.note?.trim()) return entry.note
  const compact = (entry.args || '').replace(/\s+/g, ' ').trim()
  return compact.length > 110 ? `${compact.slice(0, 110)}…` : compact
}
</script>

<template>
  <div class="process-timeline">
    <template v-for="(segment, index) in segments" :key="segment.key">
      <p v-if="segment.type === 'text'" class="process-commentary">{{ segment.text }}</p>

      <section v-else-if="segment.type === 'thinking'" class="process-section">
        <button class="process-summary thinking-summary" type="button" @click="toggle(segment, index)">
          <span
            class="thinking-label"
            :class="{ live: active && !hasVisibleText && index === segments.length - 1 }"
          >深度思考</span>
          <svg :class="{ rotated: isOpen(segment, index) }" viewBox="0 0 16 16" aria-hidden="true">
            <path d="m5 2.5 5 5.5-5 5.5" />
          </svg>
        </button>
        <div v-if="isOpen(segment, index)" class="thinking-body">{{ segment.entry.text }}</div>
      </section>

      <section v-else class="process-section tool-section">
        <button class="process-summary tool-summary" type="button" @click="toggle(segment, index)">
          <span class="tool-symbol" :class="{ pulsing: hasRunningTools(segment) }">
            <svg v-if="processTimelineIconKind(segment.tools[0]) === 'terminal'" viewBox="0 0 20 20"><path d="m4 6 3.5 3.5L4 13M10 14h6" /></svg>
            <svg v-else-if="processTimelineIconKind(segment.tools[0]) === 'pencil'" viewBox="0 0 20 20"><path d="m4 15 1-4 8-8 4 4-8 8-5 1ZM11 5l4 4" /></svg>
            <svg v-else-if="processTimelineIconKind(segment.tools[0]) === 'globe'" viewBox="0 0 20 20"><circle cx="10" cy="10" r="6.5" /><path d="M3.5 10h13M10 3.5c2 2 2.8 4 2.8 6.5S12 14.5 10 16.5M10 3.5c-2 2-2.8 4-2.8 6.5S8 14.5 10 16.5" /></svg>
            <svg v-else viewBox="0 0 20 20"><path d="M4 5.5h5l1.2 1.7H16v7.3H4z" /></svg>
          </span>
          <span class="tool-summary-text" :class="{ live: active && !hasVisibleText && index === segments.length - 1 }">{{ segment.summary }}</span>
          <span class="tool-count">{{ segment.tools.length }}</span>
          <svg class="chevron" :class="{ rotated: isOpen(segment, index) }" viewBox="0 0 16 16" aria-hidden="true">
            <path d="m5 2.5 5 5.5-5 5.5" />
          </svg>
        </button>

        <div v-if="isOpen(segment, index)" class="tool-list">
          <article v-for="entry in segment.tools" :key="entry.id" class="tool-item" :class="entry.status ?? 'done'">
            <div class="tool-item-head">
              <span class="status-dot" />
              <strong>{{ actionTitle(entry) }}</strong>
              <span v-if="entry.status === 'running'" class="tool-state running">执行中</span>
              <span v-else-if="entry.status === 'error'" class="tool-state error">失败</span>
              <span v-else class="tool-state">完成</span>
            </div>
            <p v-if="actionNote(entry)" class="tool-note">{{ actionNote(entry) }}</p>
            <details v-if="entry.args?.trim() || entry.result?.trim()" class="tool-detail">
              <summary>查看参数与结果</summary>
              <pre v-if="entry.args?.trim()">参数：{{ entry.args }}</pre>
              <pre v-if="entry.result?.trim()">结果：{{ entry.result }}</pre>
            </details>
          </article>
        </div>
      </section>
    </template>
  </div>
</template>

<style scoped>
.process-timeline {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-width: 0;
}

.process-commentary {
  margin: 0;
  color: var(--h5-text-2);
  font-size: 13px;
  line-height: 1.65;
  white-space: pre-wrap;
}

.process-section {
  min-width: 0;
}

.process-summary {
  display: inline-flex;
  max-width: 100%;
  min-height: 32px;
  align-items: center;
  gap: 6px;
  padding: 3px 6px 3px 2px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--h5-text-3);
  font-size: 12px;
  text-align: left;
}

.process-summary:active {
  background: var(--h5-primary-mist);
}

.process-summary svg {
  width: 15px;
  height: 15px;
  flex: none;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.6;
  stroke-linecap: round;
  stroke-linejoin: round;
  transition: transform 150ms ease;
}

.process-summary svg.rotated {
  transform: rotate(90deg);
}

.thinking-label,
.tool-summary-text {
  display: inline-block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.thinking-label.live,
.tool-summary-text.live {
  color: transparent;
  background-image: linear-gradient(90deg, #93a4a3 0%, #93a4a3 35%, #1d3836 50%, #93a4a3 65%, #93a4a3 100%);
  background-position: 100% 0;
  background-size: 220% 100%;
  background-clip: text;
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  animation: text-shimmer 1.7s linear infinite;
}

.tool-symbol {
  display: inline-flex;
  width: 20px;
  height: 20px;
  flex: none;
  align-items: center;
  justify-content: center;
}

.tool-symbol.pulsing {
  animation: tool-pulse 1.35s ease-in-out infinite;
}

.tool-count {
  display: inline-flex;
  min-width: 18px;
  height: 18px;
  align-items: center;
  justify-content: center;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--h5-surface-strong);
  color: var(--h5-text-3);
  font-size: 10px;
  font-weight: 650;
}

.thinking-body {
  max-height: 190px;
  margin: 4px 0 2px 8px;
  padding: 8px 10px 8px 12px;
  overflow: auto;
  border-left: 2px solid #e6d8bd;
  border-radius: 0 8px 8px 0;
  background: linear-gradient(90deg, rgba(250, 242, 223, 0.68), rgba(250, 242, 223, 0.12));
  color: var(--h5-text-3);
  font-size: 12px;
  line-height: 1.78;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.tool-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin: 4px 0 4px 8px;
  padding-left: 10px;
  border-left: 1px solid var(--h5-border);
}

.tool-item {
  min-width: 0;
  padding: 8px 9px;
  border: 1px solid var(--h5-border);
  border-radius: 10px;
  background: var(--h5-surface-soft);
}

.tool-item-head {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 6px;
}

.tool-item-head strong {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  color: var(--h5-text-2);
  font-size: 12px;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.status-dot {
  width: 7px;
  height: 7px;
  flex: none;
  border-radius: 50%;
  background: var(--h5-success);
}

.tool-item.running .status-dot {
  background: var(--h5-primary);
  box-shadow: 0 0 0 4px rgba(15, 118, 110, 0.12);
  animation: dot-pulse 1.1s ease-in-out infinite;
}

.tool-item.error .status-dot {
  background: var(--h5-danger);
}

.tool-state {
  padding: 1px 6px;
  border-radius: 999px;
  background: #e9f6f2;
  color: var(--h5-success);
  font-size: 9px;
  font-weight: 700;
}

.tool-state.running {
  background: var(--h5-primary-soft);
  color: var(--h5-primary-strong);
}

.tool-state.error {
  background: var(--h5-danger-soft);
  color: var(--h5-danger);
}

.tool-note {
  margin: 6px 0 0 13px;
  overflow: hidden;
  color: var(--h5-text-3);
  font-family: var(--h5-mono);
  font-size: 10.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tool-detail {
  margin: 7px 0 0 13px;
}

.tool-detail summary {
  color: var(--h5-primary);
  font-size: 11px;
  font-weight: 600;
}

.tool-detail pre {
  max-height: 180px;
  margin: 6px 0 0;
  padding: 8px 9px;
  overflow: auto;
  border-radius: 8px;
  background: #edf4f2;
  color: var(--h5-text-2);
  font-family: var(--h5-mono);
  font-size: 10.5px;
  line-height: 1.55;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

@keyframes text-shimmer {
  to {
    background-position: 0% 0;
  }
}

@keyframes tool-pulse {
  0%,
  100% {
    opacity: 1;
    transform: scale(1);
  }
  50% {
    opacity: 0.48;
    transform: scale(0.92);
  }
}

@keyframes dot-pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.42;
  }
}
</style>
