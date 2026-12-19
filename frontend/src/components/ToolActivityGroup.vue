<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import StepIcon from '@/components/StepIcon.vue'
import {
  processTimelineIconKind,
  processToolActionLabel,
  type ProcessTimelineEntry,
} from '@/utils/processTimeline'

const props = withDefaults(
  defineProps<{
    tools: ProcessTimelineEntry[]
    summary: string
    /** 当前 Turn 是否仍在输出。 */
    active?: boolean
    /** 已出现组边界（后续说明、回答或整轮结束），不会再有命令追加到本组。 */
    complete?: boolean
    /** 用户曾主动打开该组时，在实时输出结束并转为历史消息后仍保持打开。 */
    userOpened?: boolean
  }>(),
  { active: false, complete: false, userOpened: false },
)

const emit = defineEmits<{
  (event: 'user-state-change', open: boolean): void
}>()

const detailsRef = ref<HTMLDetailsElement>()
const hasRunning = computed(() => props.tools.some((entry) => entry.status === 'running'))

let autoOpened = false
// null 表示用户尚未干预；true/false 表示用户主动打开或收起。
let userChoice: boolean | null = props.userOpened ? true : null

function setOpen(open: boolean) {
  const details = detailsRef.value
  if (details && details.open !== open) details.open = open
}

function collapseCompletedGroup() {
  if (!autoOpened || userChoice !== null || hasRunning.value) return
  if (props.active && !props.complete) return
  setOpen(false)
  autoOpened = false
}

function onSummaryClick() {
  const willOpen = !(detailsRef.value?.open ?? false)
  autoOpened = false
  userChoice = willOpen
  emit('user-state-change', willOpen)
}

onMounted(() => {
  if (props.userOpened) {
    setOpen(true)
    return
  }
  if (props.active && hasRunning.value) {
    setOpen(true)
    autoOpened = true
  }
})

watch(hasRunning, (running) => {
  if (userChoice !== null) return
  if (running && props.active) {
    // 本组只要还会继续追加命令，就沿用同一展开状态。
    setOpen(true)
    autoOpened = true
  } else if (!running) {
    collapseCompletedGroup()
  }
})

watch(
  () => props.complete,
  () => collapseCompletedGroup(),
)

watch(
  () => props.active,
  (active) => {
    if (active) {
      if (hasRunning.value && userChoice === null) {
        setOpen(true)
        autoOpened = true
      }
      return
    }
    // 整轮结束时所有工具组都已到达边界；用户主动打开的除外。
    if (userChoice !== true) setOpen(false)
    autoOpened = false
  },
)

function actionTitle(entry: ProcessTimelineEntry) {
  return entry.title?.trim() || processToolActionLabel(entry.toolName)
}

function actionNote(entry: ProcessTimelineEntry) {
  if (entry.note?.trim()) return entry.note
  const args = entry.args?.trim()
  if (!args) return ''
  const compact = args.replace(/\s+/g, ' ')
  return compact.length > 150 ? `${compact.slice(0, 150)}…` : compact
}

function hasDetails(entry: ProcessTimelineEntry) {
  return !!(entry.args?.trim() || entry.result?.trim())
}
</script>

<template>
  <details
    ref="detailsRef"
    class="timeline-tools"
    :class="{ running: hasRunning, live: active && !complete && hasRunning }"
  >
    <summary class="timeline-activity-summary" @click.stop="onSummaryClick">
      <span class="timeline-activity-icon">
        <StepIcon :kind="processTimelineIconKind(tools[0])" />
      </span>
      <span class="timeline-activity-text">{{ summary }}</span>
      <span class="timeline-activity-caret" aria-hidden="true">›</span>
    </summary>
    <div class="timeline-tool-list">
      <details
        v-for="entry in tools"
        :key="entry.id"
        class="timeline-action"
        :class="[entry.status ?? 'done', { expandable: hasDetails(entry) }]"
      >
        <summary>
          <span class="timeline-action-rail">
            <StepIcon :kind="processTimelineIconKind(entry)" />
          </span>
          <span class="timeline-action-title">{{ actionTitle(entry) }}</span>
          <span v-if="actionNote(entry)" class="timeline-action-note">{{ actionNote(entry) }}</span>
          <span v-if="entry.status === 'running'" class="timeline-action-state">执行中</span>
          <span v-else-if="entry.status === 'error'" class="timeline-action-state is-error">失败</span>
          <span v-if="hasDetails(entry)" class="timeline-action-detail-caret" aria-hidden="true">›</span>
        </summary>
        <div v-if="hasDetails(entry)" class="timeline-action-detail">
          <pre v-if="entry.args?.trim()">参数：{{ entry.args }}</pre>
          <pre v-if="entry.result?.trim()">结果：{{ entry.result }}</pre>
        </div>
      </details>
    </div>
  </details>
</template>

<style scoped>
.timeline-tools {
  min-width: 0;
}

.timeline-activity-summary {
  display: inline-flex;
  max-width: 100%;
  appearance: none;
  align-items: center;
  gap: 8px;
  margin: 0;
  padding: 1px 5px 1px 0;
  border: 0 !important;
  border-radius: 6px;
  outline: none;
  background: transparent !important;
  box-shadow: none !important;
  color: #8b8f94;
  font: inherit;
  font-size: 14px;
  line-height: 1.5;
  list-style: none;
  cursor: pointer;
  transition:
    color 140ms ease,
    background-color 140ms ease;
}

.timeline-activity-summary::-webkit-details-marker {
  display: none;
}

.timeline-activity-summary:hover {
  background: rgba(31, 35, 41, 0.04) !important;
  color: #666b72;
}

.timeline-tools.running .timeline-activity-summary {
  color: #747980;
}

.timeline-tools.live .timeline-activity-text,
.timeline-tools.live .timeline-action.running .timeline-action-title {
  display: inline-block;
  color: transparent;
  background-image: linear-gradient(
    90deg,
    var(--text-3) 0%,
    var(--text-3) 34%,
    var(--text-1) 50%,
    var(--text-3) 66%,
    var(--text-3) 100%
  );
  background-position: 100% 0;
  background-size: 220% 100%;
  background-clip: text;
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  animation: timeline-activity-shimmer 1.8s linear infinite;
}

@keyframes timeline-activity-shimmer {
  0% {
    background-position: 100% 0;
  }
  100% {
    background-position: 0% 0;
  }
}

.timeline-tools.running .timeline-activity-icon {
  animation: timeline-pulse 1.6s ease-in-out infinite;
}

.timeline-activity-icon {
  display: inline-flex;
  width: 20px;
  height: 20px;
  flex: none;
  align-items: center;
  justify-content: center;
}

.timeline-activity-icon :deep(.step-icon) {
  width: 17px;
  height: 17px;
}

.timeline-activity-text {
  overflow: hidden;
  font-size: 14px;
  font-weight: 400;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.timeline-activity-caret,
.timeline-action-detail-caret {
  flex: none;
  color: var(--text-3);
  font-size: 16px;
  line-height: 1;
  transition: transform 150ms ease;
}

.timeline-activity-caret {
  opacity: 0;
  transition:
    transform 150ms ease,
    opacity 120ms ease;
}

.timeline-activity-summary:hover .timeline-activity-caret,
.timeline-tools[open] > .timeline-activity-summary .timeline-activity-caret {
  opacity: 1;
}

.timeline-tools[open] > .timeline-activity-summary .timeline-activity-caret,
.timeline-action[open] .timeline-action-detail-caret {
  transform: rotate(90deg);
}

.timeline-tool-list {
  display: flex;
  flex-direction: column;
  gap: 1px;
  margin-top: 2px;
}

.timeline-action {
  color: var(--text-2);
}

.timeline-action > summary {
  display: grid;
  grid-template-columns: 22px max-content minmax(0, 1fr) auto auto;
  align-items: center;
  column-gap: 8px;
  min-height: 28px;
  padding: 2px 6px 2px 2px;
  border-radius: 6px;
  list-style: none;
  cursor: default;
}

.timeline-action.expandable > summary {
  cursor: pointer;
}

.timeline-action.expandable > summary:hover {
  background: var(--bg-hover);
}

.timeline-action > summary::-webkit-details-marker {
  display: none;
}

.timeline-action-rail {
  display: inline-flex;
  width: 22px;
  height: 22px;
  align-items: center;
  justify-content: center;
  color: var(--text-3);
}

.timeline-action.running .timeline-action-rail {
  color: var(--brand);
  animation: timeline-pulse 1.6s ease-in-out infinite;
}

.timeline-action.error .timeline-action-rail {
  color: #cf222e;
}

.timeline-action-title {
  color: var(--text-2);
  font-size: 12.5px;
  font-weight: 500;
  white-space: nowrap;
}

.timeline-action.running .timeline-action-title {
  color: var(--brand);
}

.timeline-action-note {
  min-width: 0;
  overflow: hidden;
  color: var(--text-3);
  font-family: var(--hg-mono);
  font-size: 11.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.timeline-action-state {
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 10px;
  font-weight: 600;
}

.timeline-action-state.is-error {
  background: #fff1f0;
  color: #cf222e;
}

.timeline-action-detail {
  margin: 3px 6px 7px 30px;
  padding: 9px 11px;
  border-radius: 7px;
  background: var(--bg-card-muted);
}

.timeline-action-detail pre {
  max-height: 220px;
  margin: 0;
  overflow: auto;
  color: var(--text-2);
  font-family: var(--hg-mono);
  font-size: 11.5px;
  line-height: 1.55;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.timeline-action-detail pre + pre {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--line-soft);
}

@keyframes timeline-pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.45;
  }
}

@media (prefers-reduced-motion: reduce) {
  .timeline-tools.live .timeline-activity-text,
  .timeline-tools.live .timeline-action.running .timeline-action-title {
    animation: none;
    color: var(--text-2);
    background: none;
    -webkit-text-fill-color: currentColor;
  }
}
</style>
