<script setup lang="ts">
import { onMounted, ref } from 'vue'
import type { ProcessTimelineEntry } from '@/utils/processTimeline'

const props = withDefaults(
  defineProps<{
    entry: ProcessTimelineEntry
    /** 是否处于当前正在执行的实时步骤。 */
    active?: boolean
    /** 用户主动打开后，实时输出转为历史消息时继续保持展开。 */
    userOpened?: boolean
  }>(),
  { active: false, userOpened: false },
)

const emit = defineEmits<{
  (event: 'user-state-change', open: boolean): void
}>()

const detailsRef = ref<HTMLDetailsElement>()

function onSummaryClick() {
  // 点击事件的默认行为稍后才切换 open，这里先计算点击后的目标状态。
  const willOpen = !(detailsRef.value?.open ?? false)
  emit('user-state-change', willOpen)
}

onMounted(() => {
  if (props.userOpened && detailsRef.value) detailsRef.value.open = true
})
</script>

<template>
  <details ref="detailsRef" class="timeline-thinking">
    <summary
      class="timeline-thinking-summary"
      :class="{ 'is-live': active && entry.status === 'running' }"
      @click.stop="onSummaryClick"
    >
      <span class="timeline-thinking-label">深度思考</span>
      <span class="timeline-thinking-caret" aria-hidden="true">›</span>
    </summary>
    <div class="timeline-thinking-body">{{ entry.text }}</div>
  </details>
</template>

<style scoped>
.timeline-thinking {
  min-width: 0;
}

.timeline-thinking-summary {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin: 0;
  padding: 1px 5px 1px 0;
  border-radius: 6px;
  color: #8b8f94;
  font-size: 14px;
  line-height: 1.5;
  list-style: none;
  cursor: pointer;
  user-select: none;
  transition:
    color 140ms ease,
    background-color 140ms ease;
}

.timeline-thinking-summary::-webkit-details-marker {
  display: none;
}

.timeline-thinking-summary:hover {
  background: rgba(31, 35, 41, 0.04);
  color: #666b72;
}

.timeline-thinking-summary:focus-visible {
  outline: 2px solid var(--brand-tint);
  outline-offset: 2px;
}

.timeline-thinking-summary.is-live .timeline-thinking-label {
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
  animation: timeline-thinking-shimmer 1.8s linear infinite;
}

@keyframes timeline-thinking-shimmer {
  0% {
    background-position: 100% 0;
  }
  100% {
    background-position: 0% 0;
  }
}

.timeline-thinking-caret {
  color: var(--text-3);
  font-size: 16px;
  line-height: 1;
  transition: transform 150ms ease;
}

.timeline-thinking[open] > .timeline-thinking-summary .timeline-thinking-caret {
  transform: rotate(90deg);
}

.timeline-thinking-body {
  max-height: 220px;
  margin: 3px 0 1px 8px;
  padding: 6px 12px 7px 14px;
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-color: #c7ccd1 transparent;
  scrollbar-gutter: stable;
  scrollbar-width: thin;
  border-left: 2px solid #eadfca;
  background: linear-gradient(90deg, rgba(245, 235, 211, 0.24), transparent 72%);
  color: #8b8f94;
  font-size: 13px;
  line-height: 1.9;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.timeline-thinking-body::-webkit-scrollbar {
  width: 6px;
}

.timeline-thinking-body::-webkit-scrollbar-track {
  background: transparent;
}

.timeline-thinking-body::-webkit-scrollbar-thumb {
  border-radius: 999px;
  background: #c7ccd1;
}

.timeline-thinking-body::-webkit-scrollbar-thumb:hover {
  background: #aeb4bb;
}

@media (prefers-reduced-motion: reduce) {
  .timeline-thinking-summary.is-live .timeline-thinking-label {
    animation: none;
    color: var(--text-2);
    background: none;
    -webkit-text-fill-color: currentColor;
  }
}
</style>
