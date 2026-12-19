<template>
  <aside
    v-if="companionVisible && activeCompanion"
    class="mini-widget"
    :class="{
      'bubble-open': bubbleOpen,
      'is-speaking': voiceRequesting || voiceListening || voiceTranscribing,
      'is-reading': companionSpeaking,
      dragging: dragging,
    }"
    :style="widgetStyle"
    aria-label="迷你智能伙伴"
  >
    <Transition name="mini-bubble">
      <div v-if="bubbleOpen" class="mini-widget-bubble">
        <button type="button" class="bubble-close" aria-label="关闭提示" @click="bubbleOpen = false">
          ×
        </button>
        <span class="bubble-kicker">{{ activeCompanion.name }}</span>
        <strong>{{ voiceBubbleTitle }}</strong>
        <small>{{ voiceBubbleHint }}</small>
      </div>
    </Transition>

    <div
      class="mini-widget-stage"
      @contextmenu.prevent.stop="openContextMenu"
      @pointerdown="onPointerDown"
      @mousedown="onPointerDown"
      @mouseenter="dockOpen = true"
      @mouseleave="dockOpen = false"
    >
      <Transition name="mini-dock">
        <div v-if="dockOpen" class="mini-widget-dock">
          <button type="button" title="自定义伙伴" aria-label="自定义伙伴" @click="customizeCompanion">
            <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
              <path
                d="M11.8 3.2 16.8 8.2 7.4 17.6H2.4v-5L11.8 3.2Z"
                stroke="currentColor"
                stroke-width="1.5"
                stroke-linejoin="round"
              />
              <path d="m10.3 4.7 5 5M9.2 16.8h8.2" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" />
            </svg>
          </button>
          <button type="button" title="语音输入" aria-label="语音输入" @click="openVoiceInput">
            <span class="widget-wave" aria-hidden="true"><i></i><i></i><i></i><i></i><i></i></span>
          </button>
          <button
            type="button"
            class="mini-widget-zoom"
            :class="{ active: widgetScale > 1.001 }"
            :title="zoomButtonTitle"
            :aria-label="zoomButtonTitle"
            @click="onZoomButtonClick"
            @contextmenu.prevent.stop="zoomOut"
          >
            <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
              <circle cx="8.8" cy="8.8" r="5.3" stroke="currentColor" stroke-width="1.5" />
              <path
                d="m12.8 12.8 3.9 3.9M6.2 8.8h5.2M8.8 6.2v5.2"
                stroke="currentColor"
                stroke-width="1.5"
                stroke-linecap="round"
              />
            </svg>
          </button>
          <button type="button" title="隐藏迷你界面" aria-label="隐藏迷你界面" @click="hideWidget">
            <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
              <path
                d="m6.6 12.8-2.4 2.4M13.4 12.8l2.4 2.4M5.8 6.8a7.5 7.5 0 0 0-2 5.2c0 .8 1.8 3.6 4.5 4.8M14.2 6.8a7.5 7.5 0 0 1 2 5.2c0 .8-1.8 3.6-4.5 4.8"
                stroke="currentColor"
                stroke-width="1.5"
                stroke-linecap="round"
              />
            </svg>
          </button>
        </div>
      </Transition>

      <span class="mini-widget-halo" :style="haloStyle" aria-hidden="true"></span>
      <button
        type="button"
        class="mini-widget-avatar"
        :aria-label="companionSpeaking ? `${activeCompanion.name} 正在朗读` : `打开 ${activeCompanion.name} 快捷操作`"
        title="单击打开快捷操作，双击语音输入"
        @click="toggleBubble"
        @dblclick.prevent.stop="handleAvatarDoubleClick"
        @focus="dockOpen = true"
        @blur="dockOpen = false"
      >
        <MiniCompanionAvatar
          :variant="activeCompanion.variant"
          :label="activeCompanion.name"
          :speaking="companionSpeaking"
        />
      </button>

      <span v-if="!dockOpen" class="mini-widget-status" aria-hidden="true">
        <i></i>
        {{ voiceStatusLabel }}
      </span>
    </div>

    <Transition name="mini-context">
      <div
        v-if="contextMenuOpen"
        class="mini-context-menu"
        :style="contextMenuStyle"
        role="menu"
        @click.stop
        @contextmenu.prevent
      >
        <button type="button" role="menuitem" @click="openCompanionSettings">
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
            <circle cx="10" cy="10" r="2.6" stroke="currentColor" stroke-width="1.45" />
            <path
              d="M16.1 11.2a6.7 6.7 0 0 0 0-2.4l1.5-1.1-1.7-2.9-1.7.7a7 7 0 0 0-2.1-1.2L11.8 2.5H8.2l-.3 1.8a7 7 0 0 0-2.1 1.2l-1.7-.7-1.7 2.9 1.5 1.1a6.7 6.7 0 0 0 0 2.4l-1.5 1.1 1.7 2.9 1.7-.7a7 7 0 0 0 2.1 1.2l.3 1.8h3.6l.3-1.8a7 7 0 0 0 2.1-1.2l1.7.7 1.7-2.9-1.5-1.1Z"
              stroke="currentColor"
              stroke-width="1.35"
              stroke-linecap="round"
              stroke-linejoin="round"
            />
          </svg>
          <span>设置</span>
        </button>
        <button type="button" role="menuitem" @click="zoomInFromMenu">
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
            <circle cx="8.8" cy="8.8" r="5.3" stroke="currentColor" stroke-width="1.45" />
            <path
              d="m12.8 12.8 3.9 3.9M6.2 8.8h5.2M8.8 6.2v5.2"
              stroke="currentColor"
              stroke-width="1.45"
              stroke-linecap="round"
            />
          </svg>
          <span>放大</span>
        </button>
        <button type="button" role="menuitem" @click="zoomOutFromMenu">
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
            <circle cx="8.8" cy="8.8" r="5.3" stroke="currentColor" stroke-width="1.45" />
            <path
              d="m12.8 12.8 3.9 3.9M6.2 8.8h5.2"
              stroke="currentColor"
              stroke-width="1.45"
              stroke-linecap="round"
            />
          </svg>
          <span>缩小</span>
        </button>
        <button v-if="widgetScale > 1.001" type="button" role="menuitem" @click="resetZoomFromMenu">
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
            <path
              d="M4.2 10a5.8 5.8 0 1 0 1.7-4.1M4 4.4v4.3h4.3"
              stroke="currentColor"
              stroke-width="1.45"
              stroke-linecap="round"
              stroke-linejoin="round"
            />
          </svg>
          <span>恢复默认大小</span>
        </button>
        <button type="button" role="menuitem" @click="hideFromContextMenu">
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
            <path
              d="M3 3.5 17 17.5M8.1 5.5A7 7 0 0 1 10 5.3c4 0 6.7 3.7 6.7 4.7 0 .7-.8 2-2.1 3.1M5.2 7.1C3.7 8.2 2.9 9.6 2.9 10c0 1 2.8 4.7 7.1 4.7.8 0 1.6-.1 2.3-.4"
              stroke="currentColor"
              stroke-width="1.45"
              stroke-linecap="round"
              stroke-linejoin="round"
            />
          </svg>
          <span>隐藏迷你界面</span>
        </button>
      </div>
    </Transition>
  </aside>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import MiniCompanionAvatar from '@/components/MiniCompanionAvatar.vue'
import { useMiniCompanion } from '@/composables/miniCompanion'
import { useVoiceInput } from '@/composables/voiceInput'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()
const { companionVisible, companionSpeaking, activeCompanion, setCompanionVisible } = useMiniCompanion()
const {
  listening: voiceListening,
  requesting: voiceRequesting,
  transcribing: voiceTranscribing,
  error: voiceError,
  startVoiceInput,
  stopVoiceInput,
  cancelVoiceInput,
} = useVoiceInput()
const canUseVoiceInput = computed(() => auth.hasPermi('chat:voice:transcribe'))
const voiceBubbleTitle = computed(() => {
  if (voiceTranscribing.value) return '我正在识别你的语音…'
  if (voiceRequesting.value) return '请允许我使用麦克风。'
  if (voiceListening.value) return '我正在认真听。'
  if (voiceError.value) return '麦克风没有准备好。'
  if (companionSpeaking.value) return '我正在认真朗读这段内容。'
  return '随时待命，有什么想做的？'
})
const voiceBubbleHint = computed(() => {
  if (voiceTranscribing.value) return '请稍等，马上把内容写进输入框。'
  if (voiceRequesting.value) return '请在 Chrome 地址栏点击“允许”，授权后即可开始说话。'
  if (voiceListening.value) return '说出你的想法，说“发送”会自动发送；再次点击也可结束。'
  if (voiceError.value) return voiceError.value
  if (companionSpeaking.value) return '点击回答下方的喇叭即可停止朗读。'
  return '点击我可以打开快捷操作。'
})
const voiceStatusLabel = computed(() => {
  if (voiceTranscribing.value) return '识别中'
  if (voiceRequesting.value) return '等待授权'
  if (voiceListening.value) return '聆听中'
  if (voiceError.value) return '需要处理'
  if (companionSpeaking.value) return '朗读中'
  return '在线'
})
const bubbleOpen = ref(true)
const dockOpen = ref(false)
const contextMenuOpen = ref(false)
const contextMenuX = ref(0)
const contextMenuY = ref(0)
const dragging = ref(false)
const MIN_WIDGET_SCALE = 1
const WIDGET_ZOOM_STEP = 1.2
const SCALE_STORAGE_KEY = 'harness-mini-companion-scale'
const widgetScale = ref(readStoredScale())
const widgetScalePercent = computed(() => Math.round(widgetScale.value * 100))
const zoomButtonTitle = computed(() => {
  if (widgetScale.value > MIN_WIDGET_SCALE + 0.001) {
    return `放大迷你智能体（当前 ${widgetScalePercent.value}%；右键或按住 Shift 点击缩小）`
  }
  return '放大迷你智能体（右键或按住 Shift 点击可缩小）'
})
const position = ref(
  typeof window === 'undefined'
    ? { x: 0, y: 0 }
    : clampPosition(readStoredPosition() ?? defaultPosition()),
)
let bubbleTimer: number | undefined
let dragState: {
  pointerId: number
  startX: number
  startY: number
  originX: number
  originY: number
  moved: boolean
} | null = null
let suppressClick = false

const WIDGET_SIZE = 116
const POSITION_STORAGE_KEY = 'harness-mini-companion-pos'

const widgetStyle = computed(() => ({
  left: `${position.value.x}px`,
  top: `${position.value.y}px`,
  '--mini-scale': String(widgetScale.value),
  '--mini-scale-active': String(widgetScale.value * 0.97),
}))

const haloStyle = computed(() => ({
  left: `${108 - 50 * widgetScale.value}px`,
  width: `${78 * widgetScale.value}px`,
  height: `${18 * widgetScale.value}px`,
}))

const contextMenuStyle = computed(() => ({
  left: `${contextMenuX.value}px`,
  top: `${contextMenuY.value}px`,
}))

interface WidgetPosition {
  x: number
  y: number
}

function readStoredPosition(): WidgetPosition | null {
  try {
    const raw = localStorage.getItem(POSITION_STORAGE_KEY)
    if (!raw) return null
    const parsed = JSON.parse(raw) as WidgetPosition
    if (typeof parsed?.x === 'number' && typeof parsed?.y === 'number') {
      return parsed
    }
    return null
  } catch {
    return null
  }
}

function defaultPosition(): WidgetPosition {
  return {
    x: window.innerWidth - WIDGET_SIZE - 26,
    y: window.innerHeight - WIDGET_SIZE - 30,
  }
}

function clampPosition(value: WidgetPosition): WidgetPosition {
  const maxX = Math.max(8, window.innerWidth - WIDGET_SIZE - 8)
  const maxY = Math.max(8, window.innerHeight - WIDGET_SIZE - 8)
  return {
    x: Math.min(Math.max(8, value.x), maxX),
    y: Math.min(Math.max(8, value.y), maxY),
  }
}

function savePosition() {
  try {
    localStorage.setItem(POSITION_STORAGE_KEY, JSON.stringify(position.value))
  } catch {
    // 本地存储不可用时仅保留当前页面内的位置。
  }
}

function readStoredScale(): number {
  try {
    const raw = localStorage.getItem(SCALE_STORAGE_KEY)
    const parsed = raw === null ? MIN_WIDGET_SCALE : Number(raw)
    if (Number.isFinite(parsed) && parsed >= MIN_WIDGET_SCALE) {
      return parsed
    }
  } catch {
    // 本地存储不可用时使用默认大小。
  }
  return MIN_WIDGET_SCALE
}

function zoomIn() {
  const next = Math.round(widgetScale.value * WIDGET_ZOOM_STEP * 10000) / 10000
  if (!Number.isFinite(next)) return
  widgetScale.value = next
}

function zoomOut() {
  if (widgetScale.value <= MIN_WIDGET_SCALE + 0.001) {
    widgetScale.value = MIN_WIDGET_SCALE
    return
  }
  const next = Math.round((widgetScale.value / WIDGET_ZOOM_STEP) * 10000) / 10000
  widgetScale.value = Math.max(MIN_WIDGET_SCALE, next)
}

function resetZoom() {
  widgetScale.value = MIN_WIDGET_SCALE
}

function onZoomButtonClick(event: MouseEvent) {
  if (event.shiftKey || event.altKey) {
    zoomOut()
  } else {
    zoomIn()
  }
}

function onPointerDown(event: PointerEvent | MouseEvent) {
  if (dragState) return
  if (event.button !== 0) return
  const target = event.target as HTMLElement | null
  if (target?.closest('.mini-widget-dock') || target?.closest('.mini-widget-bubble')) return
  dragState = {
    pointerId: (event as PointerEvent).pointerId ?? -1,
    startX: event.clientX,
    startY: event.clientY,
    originX: position.value.x,
    originY: position.value.y,
    moved: false,
  }
  window.addEventListener('pointermove', onPointerMove)
  window.addEventListener('pointerup', onPointerUp)
  window.addEventListener('pointercancel', onPointerUp)
  window.addEventListener('mousemove', onPointerMove)
  window.addEventListener('mouseup', onPointerUp)
}

function onPointerMove(event: PointerEvent | MouseEvent) {
  if (!dragState) return
  const dx = event.clientX - dragState.startX
  const dy = event.clientY - dragState.startY
  if (!dragState.moved && Math.hypot(dx, dy) < 8) return
  if (!dragState.moved) {
    dragState.moved = true
    dragging.value = true
    dockOpen.value = false
    bubbleOpen.value = false
  }
  position.value = clampPosition({
    x: dragState.originX + dx,
    y: dragState.originY + dy,
  })
}

function onPointerUp() {
  if (!dragState) return
  const moved = dragState.moved
  dragState = null
  dragging.value = false
  window.removeEventListener('pointermove', onPointerMove)
  window.removeEventListener('pointerup', onPointerUp)
  window.removeEventListener('pointercancel', onPointerUp)
  window.removeEventListener('mousemove', onPointerMove)
  window.removeEventListener('mouseup', onPointerUp)
  if (moved) {
    suppressClick = true
    window.setTimeout(() => {
      suppressClick = false
    }, 0)
    savePosition()
  }
}

function scheduleGreeting() {
  window.clearTimeout(bubbleTimer)
  bubbleTimer = window.setTimeout(() => {
    if (
      !dockOpen.value &&
      !voiceRequesting.value &&
      !voiceListening.value &&
      !voiceTranscribing.value
    ) {
      bubbleOpen.value = false
    }
  }, 5200)
}

function toggleBubble() {
  if (suppressClick) return
  bubbleOpen.value = !bubbleOpen.value
  if (bubbleOpen.value) scheduleGreeting()
}

function handleAvatarDoubleClick() {
  if (suppressClick) return
  openVoiceInput()
}

function openVoiceInput() {
  contextMenuOpen.value = false
  dockOpen.value = false
  bubbleOpen.value = false
  if (!canUseVoiceInput.value) {
    ElMessage.warning('当前账号没有语音识别权限')
    if (router.currentRoute.value.path !== '/') void router.push('/')
    return
  }
  if (voiceTranscribing.value) {
    if (router.currentRoute.value.path !== '/') void router.push('/')
    return
  }
  if (voiceRequesting.value) {
    cancelVoiceInput()
    if (router.currentRoute.value.path !== '/') void router.push('/')
    return
  }
  if (voiceListening.value) {
    stopVoiceInput()
    if (router.currentRoute.value.path !== '/') void router.push('/')
    return
  }
  startVoiceInput()
  if (router.currentRoute.value.path !== '/') {
    void router.push('/')
  }
}

function hideWidget() {
  setCompanionVisible(false)
  contextMenuOpen.value = false
  ElMessage.success('迷你界面已隐藏，可在设置中重新显示')
}

function customizeCompanion() {
  openCompanionSettings()
}

function openContextMenu(event: MouseEvent) {
  const menuWidth = 205
  const menuHeight = widgetScale.value > MIN_WIDGET_SCALE + 0.001 ? 224 : 180
  const fitsRight = event.clientX + menuWidth <= window.innerWidth - 10
  const fitsBelow = event.clientY + menuHeight <= window.innerHeight - 10
  contextMenuX.value = Math.max(
    10,
    fitsRight ? event.clientX : event.clientX - menuWidth - 8,
  )
  contextMenuY.value = Math.max(
    10,
    fitsBelow ? event.clientY : event.clientY - menuHeight - 8,
  )
  contextMenuOpen.value = true
  dockOpen.value = false
  bubbleOpen.value = false
}

function openCompanionSettings() {
  contextMenuOpen.value = false
  dockOpen.value = false
  bubbleOpen.value = false
  window.dispatchEvent(
    new CustomEvent('harness:open-settings', {
      detail: { section: 'companion' },
    }),
  )
}

function hideFromContextMenu() {
  contextMenuOpen.value = false
  hideWidget()
}

function zoomInFromMenu() {
  zoomIn()
  contextMenuOpen.value = false
}

function zoomOutFromMenu() {
  zoomOut()
  contextMenuOpen.value = false
}

function resetZoomFromMenu() {
  resetZoom()
  contextMenuOpen.value = false
}

function handleDocumentPointerDown(event: PointerEvent) {
  if (!contextMenuOpen.value) return
  const target = event.target as HTMLElement | null
  if (target?.closest('.mini-context-menu') || target?.closest('.mini-widget-stage')) return
  contextMenuOpen.value = false
}

function handleDocumentKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') contextMenuOpen.value = false
}

function handleWindowResize() {
  contextMenuOpen.value = false
  position.value = clampPosition(position.value)
}

watch(
  () => activeCompanion.value?.id,
  () => {
    bubbleOpen.value = true
    dockOpen.value = false
    scheduleGreeting()
  },
)

watch(companionSpeaking, (speaking) => {
  if (speaking) bubbleOpen.value = false
})

watch(widgetScale, (scale) => {
  try {
    localStorage.setItem(SCALE_STORAGE_KEY, String(scale))
  } catch {
    // 本地存储不可用时仅保留当前页面内的缩放。
  }
})

onMounted(() => {
  scheduleGreeting()
  document.addEventListener('pointerdown', handleDocumentPointerDown)
  document.addEventListener('keydown', handleDocumentKeydown)
  window.addEventListener('resize', handleWindowResize)
})

onBeforeUnmount(() => {
  window.clearTimeout(bubbleTimer)
  window.removeEventListener('pointermove', onPointerMove)
  window.removeEventListener('pointerup', onPointerUp)
  window.removeEventListener('pointercancel', onPointerUp)
  window.removeEventListener('mousemove', onPointerMove)
  window.removeEventListener('mouseup', onPointerUp)
  document.removeEventListener('pointerdown', handleDocumentPointerDown)
  document.removeEventListener('keydown', handleDocumentKeydown)
  window.removeEventListener('resize', handleWindowResize)
})
</script>

<style scoped>
.mini-widget {
  position: fixed;
  z-index: 1600;
  width: 116px;
  height: 116px;
  pointer-events: none;
}

.mini-widget.dragging {
  cursor: grabbing;
}

.mini-widget-stage {
  position: absolute;
  inset: 0;
  pointer-events: auto;
  touch-action: none;
  cursor: grab;
}

.mini-widget.dragging .mini-widget-stage {
  cursor: grabbing;
}

.mini-widget-avatar {
  position: absolute;
  inset: 5px 8px 0;
  display: block;
  width: 100px;
  height: 100px;
  padding: 0;
  border: 0;
  background: transparent;
  color: inherit;
  cursor: pointer;
  filter: drop-shadow(0 12px 18px rgba(39, 53, 92, 0.2));
  transform: scale(var(--mini-scale, 1));
  transform-origin: 100% 100%;
  transition: filter 180ms ease, transform 180ms ease;
  will-change: transform;
  z-index: 1;
}

.mini-widget-avatar:hover,
.mini-widget-avatar:focus-visible {
  outline: none;
  filter: drop-shadow(0 16px 23px rgba(39, 53, 92, 0.27));
  transform: translateY(-2px) scale(var(--mini-scale, 1));
}

.mini-widget-avatar:active {
  transform: translateY(0) scale(var(--mini-scale-active, 0.97));
}

.mini-widget-halo {
  position: absolute;
  left: 58px;
  bottom: 4px;
  width: 78px;
  height: 18px;
  border-radius: 50%;
  transform: translateX(-50%);
  background: radial-gradient(ellipse, color-mix(in srgb, var(--brand) 28%, transparent), transparent 70%);
  opacity: 0.65;
  animation: widget-halo 3.4s ease-in-out infinite;
}

.mini-widget-status {
  position: absolute;
  right: 0;
  bottom: 12px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 7px;
  border: 1px solid color-mix(in srgb, var(--line) 72%, transparent);
  border-radius: 100px;
  background: color-mix(in srgb, var(--bg-card) 94%, transparent);
  box-shadow: 0 4px 13px rgba(42, 49, 59, 0.08);
  color: var(--text-2);
  font-size: 9.5px;
  font-weight: 600;
  backdrop-filter: blur(9px);
  z-index: 3;
}

.mini-widget-status i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: #27b87a;
  box-shadow: 0 0 0 3px rgba(39, 184, 122, 0.14);
}

.mini-widget.is-speaking .mini-widget-status i {
  animation: widget-pulse 1s ease-in-out infinite;
}

.mini-widget.is-reading .mini-widget-halo {
  animation-duration: 1.15s;
  opacity: 0.9;
}

.mini-widget.is-reading .mini-widget-status i {
  background: var(--brand);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--brand) 20%, transparent);
  animation: widget-pulse 0.62s ease-in-out infinite;
}

.mini-widget-bubble {
  position: absolute;
  right: 0;
  bottom: calc(100% + 10px);
  width: 224px;
  padding: 12px 28px 12px 14px;
  border: 1px solid color-mix(in srgb, var(--line) 76%, transparent);
  border-radius: 14px 14px 4px 14px;
  background: color-mix(in srgb, var(--bg-card) 96%, transparent);
  box-shadow:
    0 14px 36px rgba(35, 43, 55, 0.13),
    0 2px 8px rgba(35, 43, 55, 0.05);
  color: var(--text-1);
  pointer-events: auto;
  backdrop-filter: blur(14px);
  z-index: 5;
}

.mini-widget-bubble::after {
  content: '';
  position: absolute;
  right: -1px;
  bottom: -9px;
  width: 14px;
  height: 14px;
  border-right: 1px solid color-mix(in srgb, var(--line) 76%, transparent);
  background: var(--bg-card);
  clip-path: polygon(0 0, 100% 0, 100% 100%);
}

.bubble-kicker {
  display: block;
  margin-bottom: 3px;
  color: var(--brand);
  font-size: 9.5px;
  font-weight: 700;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}

.mini-widget-bubble strong {
  display: block;
  font-size: 12px;
  font-weight: 650;
  line-height: 1.45;
}

.mini-widget-bubble small {
  display: block;
  margin-top: 3px;
  color: var(--text-3);
  font-size: 10px;
  line-height: 1.45;
}

.bubble-close {
  position: absolute;
  top: 5px;
  right: 6px;
  display: grid;
  width: 20px;
  height: 20px;
  place-items: center;
  padding: 0;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--text-3);
  font-size: 15px;
  cursor: pointer;
}

.bubble-close:hover {
  background: var(--bg-hover);
  color: var(--text-1);
}

.mini-widget-dock {
  position: absolute;
  right: 14px;
  bottom: 102px;
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 5px;
  border: 1px solid color-mix(in srgb, var(--line) 72%, transparent);
  border-radius: 14px;
  background: color-mix(in srgb, var(--bg-card) 94%, transparent);
  box-shadow:
    0 12px 30px rgba(34, 42, 55, 0.14),
    0 2px 8px rgba(34, 42, 55, 0.05);
  pointer-events: auto;
  backdrop-filter: blur(13px);
  z-index: 4;
}

.mini-widget-dock button {
  display: grid;
  width: 32px;
  height: 29px;
  place-items: center;
  padding: 0;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--text-2);
  cursor: pointer;
  transition: background-color 150ms ease, color 150ms ease;
}

.mini-widget-dock button:hover {
  background: var(--bg-hover);
  color: var(--text-1);
}

.mini-widget-dock button.active {
  background: color-mix(in srgb, var(--brand) 14%, transparent);
  color: var(--brand);
}

.mini-widget-dock button.active:hover {
  background: color-mix(in srgb, var(--brand) 20%, transparent);
  color: var(--brand);
}

.mini-widget-dock svg {
  width: 17px;
  height: 17px;
}

.widget-wave {
  display: inline-flex;
  height: 17px;
  align-items: center;
  gap: 2px;
}

.widget-wave i {
  display: block;
  width: 2px;
  border-radius: 3px;
  background: currentColor;
  animation: widget-voice 1.15s ease-in-out infinite;
}

.widget-wave i:nth-child(1),
.widget-wave i:nth-child(5) {
  height: 6px;
}

.widget-wave i:nth-child(2),
.widget-wave i:nth-child(4) {
  height: 11px;
  animation-delay: 80ms;
}

.widget-wave i:nth-child(3) {
  height: 16px;
  animation-delay: 160ms;
}

.mini-context-menu {
  position: fixed;
  z-index: 1700;
  display: flex;
  width: 190px;
  flex-direction: column;
  gap: 2px;
  padding: 6px;
  border: 1px solid color-mix(in srgb, var(--line) 78%, transparent);
  border-radius: 15px;
  background: color-mix(in srgb, var(--bg-card) 97%, transparent);
  box-shadow:
    0 18px 46px rgba(25, 31, 42, 0.16),
    0 3px 10px rgba(25, 31, 42, 0.07);
  pointer-events: auto;
  backdrop-filter: blur(16px);
}

.mini-context-menu button {
  display: flex;
  width: 100%;
  height: 40px;
  align-items: center;
  gap: 12px;
  padding: 0 12px;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: var(--text-1);
  font: inherit;
  font-size: 12.5px;
  font-weight: 500;
  text-align: left;
  cursor: pointer;
  transition: background-color 140ms ease, color 140ms ease;
}

.mini-context-menu button:hover,
.mini-context-menu button:focus-visible {
  outline: none;
  background: var(--bg-hover);
  color: var(--text-1);
}

.mini-context-menu button:active {
  background: var(--bg-active);
}

.mini-context-menu svg {
  width: 18px;
  height: 18px;
  flex: none;
  color: var(--text-2);
}

.mini-bubble-enter-active,
.mini-bubble-leave-active,
.mini-dock-enter-active,
.mini-dock-leave-active,
.mini-context-enter-active,
.mini-context-leave-active {
  transition: opacity 160ms ease, transform 180ms cubic-bezier(0.2, 0, 0, 1);
}

.mini-bubble-enter-from,
.mini-bubble-leave-to {
  opacity: 0;
  transform: translate(7px, 8px) scale(0.96);
}

.mini-dock-enter-from,
.mini-dock-leave-to {
  opacity: 0;
  transform: translateY(5px) scale(0.94);
}

.mini-context-enter-from,
.mini-context-leave-to {
  opacity: 0;
  transform: translateY(-4px) scale(0.95);
  transform-origin: top left;
}

@keyframes widget-halo {
  0%,
  100% {
    opacity: 0.42;
    transform: translateX(-50%) scale(0.9);
  }
  50% {
    opacity: 0.72;
    transform: translateX(-50%) scale(1.05);
  }
}

@keyframes widget-pulse {
  0%,
  100% {
    transform: scale(0.8);
    opacity: 0.65;
  }
  50% {
    transform: scale(1.25);
    opacity: 1;
  }
}

@keyframes widget-voice {
  0%,
  100% {
    transform: scaleY(0.7);
  }
  50% {
    transform: scaleY(1);
  }
}

@media (max-width: 720px) {
  .mini-widget {
    transform: scale(0.88);
    transform-origin: right bottom;
  }
}

@media (prefers-reduced-motion: reduce) {
  .mini-widget-halo,
  .mini-widget-status i,
  .widget-wave i {
    animation: none;
  }
}
</style>
