<template>
  <Transition name="dh-fade">
    <section v-if="visible" class="digital-human-panel" aria-label="肥鱼数字人">
      <header class="dh-head">
        <span class="dh-live-dot" :class="state" />
        <strong>{{ label || '肥鱼数字人' }}</strong>
        <button type="button" class="dh-close" aria-label="关闭数字人" @click="emit('close')">×</button>
      </header>
      <div class="dh-stage">
        <video
          ref="videoRef"
          class="dh-video"
          autoplay
          muted
          playsinline
          @click="resumePlayback"
        />
        <button v-if="needsGesture" type="button" class="dh-play" @click="resumePlayback">
          点击播放
        </button>
        <div v-if="state === 'connecting'" class="dh-overlay">
          <span class="dh-spinner" />
          <span>正在连接本地数字人…</span>
        </div>
        <div v-else-if="state === 'error'" class="dh-overlay error">
          <span>{{ errorDetail || '数字人连接失败' }}</span>
          <button type="button" @click="retryConnect">重试</button>
        </div>
      </div>
      <footer class="dh-foot">
        <span>{{ stateLabel }}</span>
        <span class="dh-badge">OpenTalking · 本地</span>
      </footer>
    </section>
  </Transition>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import {
  DigitalHumanClient,
  type DigitalHumanState,
} from '@/api/digitalHuman'

const props = withDefaults(
  defineProps<{
    visible: boolean
    label?: string
  }>(),
  { label: '肥鱼数字人' },
)

const emit = defineEmits<{
  (event: 'close'): void
  (event: 'speaking', speaking: boolean): void
  (event: 'state', state: DigitalHumanState): void
}>()

const videoRef = ref<HTMLVideoElement | null>(null)
const state = ref<DigitalHumanState>('idle')
const errorDetail = ref('')
const needsGesture = ref(false)

const stateLabel = computed(() => {
  if (state.value === 'speaking') return '正在播报'
  if (state.value === 'connected') return '已连接'
  if (state.value === 'connecting') return '连接中'
  if (state.value === 'error') return '连接异常'
  return '待连接'
})

const client = new DigitalHumanClient({
  onState(nextState, detail) {
    state.value = nextState
    if (nextState === 'error') errorDetail.value = detail || ''
    if (nextState !== 'error') errorDetail.value = ''
    emit('state', nextState)
  },
  onStream(stream) {
    const video = videoRef.value
    if (!video) return
    video.srcObject = stream
    void startMutedPlayback()
  },
  onSpeakingChange(speaking) {
    emit('speaking', speaking)
  },
})

async function startMutedPlayback() {
  const video = videoRef.value
  if (!video) return
  video.muted = true
  try {
    await video.play()
    needsGesture.value = false
  } catch {
    needsGesture.value = true
  }
}

async function resumePlayback() {
  const video = videoRef.value
  if (!video) return
  video.muted = false
  try {
    await video.play()
    needsGesture.value = false
  } catch {
    video.muted = true
    try {
      await video.play()
    } catch {
      // The explicit play button remains available.
    }
    needsGesture.value = true
  }
}

async function connect() {
  await nextTick()
  try {
    await client.connect()
  } catch {
    // 状态由客户端回调统一呈现，调用方可以根据异常决定是否降级。
    throw new Error(state.value === 'error' ? errorDetail.value : '数字人连接失败')
  }
}

async function retryConnect() {
  client.close(false)
  try {
    await client.connect()
  } catch {
    // 错误已显示在面板内。
  }
}

async function speak(text: string, interrupt = true) {
  errorDetail.value = ''
  void resumePlayback()
  await client.speak(text, interrupt)
}

async function stop() {
  await client.interrupt()
}

function disconnect() {
  client.close()
  const video = videoRef.value
  if (video) video.srcObject = null
  needsGesture.value = false
}

watch(
  () => props.visible,
  (visible) => {
    if (visible) {
      void connect().catch(() => undefined)
    } else {
      disconnect()
    }
  },
  { immediate: true },
)

onBeforeUnmount(() => client.close(false))

defineExpose({ connect, speak, stop, disconnect })
</script>

<style scoped>
.digital-human-panel {
  position: fixed;
  right: 12px;
  bottom: 150px;
  z-index: 80;
  width: min(72vw, 236px);
  overflow: hidden;
  border: 1px solid rgba(111, 207, 244, 0.42);
  border-radius: 18px;
  background: #0b1f36;
  box-shadow: 0 16px 40px rgba(5, 27, 52, 0.34);
  color: #eaf9ff;
}

.dh-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 10px 8px 12px;
  font-size: 12px;
  background: rgba(7, 25, 44, 0.96);
}

.dh-head strong {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12px;
}

.dh-live-dot {
  width: 7px;
  height: 7px;
  flex: none;
  border-radius: 50%;
  background: #8095a8;
}

.dh-live-dot.connected,
.dh-live-dot.speaking {
  background: #3ce6a4;
  box-shadow: 0 0 0 4px rgba(60, 230, 164, 0.14);
}

.dh-live-dot.speaking {
  animation: dh-pulse 1s ease-in-out infinite;
}

.dh-live-dot.connecting {
  background: #f5bc55;
}

.dh-live-dot.error {
  background: #ff6f7f;
}

.dh-close {
  width: 24px;
  height: 24px;
  padding: 0;
  border: 0;
  border-radius: 50%;
  background: rgba(255, 255, 255, 0.09);
  color: #eaf9ff;
  font-size: 18px;
  line-height: 1;
}

.dh-stage {
  position: relative;
  aspect-ratio: 4 / 5;
  background: radial-gradient(circle at 50% 30%, #17466b 0%, #07182b 72%);
}

.dh-video {
  width: 100%;
  height: 100%;
  display: block;
  object-fit: cover;
  object-position: 50% 0;
  background: transparent;
}

.dh-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 9px;
  padding: 16px;
  background: rgba(4, 18, 33, 0.72);
  font-size: 12px;
  text-align: center;
}

.dh-overlay.error {
  color: #ffd1d6;
}

.dh-overlay button,
.dh-play {
  padding: 6px 12px;
  border: 1px solid rgba(155, 230, 255, 0.48);
  border-radius: 999px;
  background: rgba(20, 83, 123, 0.9);
  color: #fff;
  font-size: 12px;
}

.dh-play {
  position: absolute;
  left: 50%;
  top: 50%;
  transform: translate(-50%, -50%);
}

.dh-spinner {
  width: 22px;
  height: 22px;
  border: 2px solid rgba(190, 238, 255, 0.25);
  border-top-color: #7fe3ff;
  border-radius: 50%;
  animation: dh-spin 0.8s linear infinite;
}

.dh-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 7px 11px 8px;
  font-size: 10px;
  color: #b7d4e6;
  background: rgba(7, 25, 44, 0.96);
}

.dh-badge {
  color: #78d7f7;
}

.dh-fade-enter-active,
.dh-fade-leave-active {
  transition: opacity 0.18s ease, transform 0.18s ease;
}

.dh-fade-enter-from,
.dh-fade-leave-to {
  opacity: 0;
  transform: translateY(8px) scale(0.97);
}

@keyframes dh-spin {
  to {
    transform: rotate(360deg);
  }
}

@keyframes dh-pulse {
  50% {
    box-shadow: 0 0 0 6px rgba(60, 230, 164, 0.06);
  }
}
</style>
