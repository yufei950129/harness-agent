<script setup lang="ts">
import { computed } from 'vue'
import type { SessionSummary } from '@/api/trajectory'
import MiniCompanionAvatar from './MiniCompanionAvatar.vue'
import type { CompanionVariant } from '@/composables/miniCompanion'

const props = defineProps<{
  open: boolean
  sessions: SessionSummary[]
  currentSessionId: string
  username: string
  loading?: boolean
  companionVariant: CompanionVariant
  companionLabel: string
}>()

const emit = defineEmits<{
  (event: 'close'): void
  (event: 'new-chat'): void
  (event: 'select', sessionId: string): void
  (event: 'more', session: SessionSummary): void
  (event: 'logout'): void
}>()

const orderedSessions = computed(() =>
  [...props.sessions].sort((a, b) => {
    if (!!a.pinned !== !!b.pinned) return a.pinned ? -1 : 1
    return (b.updatedAt || 0) - (a.updatedAt || 0)
  }),
)

function formatTime(timestamp: number) {
  if (!timestamp) return ''
  const date = new Date(timestamp)
  const now = new Date()
  const sameDay = date.toDateString() === now.toDateString()
  if (sameDay) return `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
  if (date.getFullYear() === now.getFullYear()) return `${date.getMonth() + 1}/${date.getDate()}`
  return `${date.getFullYear()}/${date.getMonth() + 1}/${date.getDate()}`
}
</script>

<template>
  <Transition name="drawer-fade">
    <div v-if="open" class="drawer-backdrop" @click="emit('close')" />
  </Transition>
  <Transition name="drawer-slide">
    <aside v-if="open" class="session-drawer safe-top safe-bottom">
      <header class="drawer-head">
        <div class="brand-line">
          <span class="drawer-avatar">
            <MiniCompanionAvatar :variant="companionVariant" :label="companionLabel" />
          </span>
          <div>
            <strong>肥鱼智能体</strong>
            <span>{{ username || '已登录用户' }}</span>
          </div>
        </div>
        <button class="icon-btn" type="button" aria-label="关闭会话列表" @click="emit('close')">
          <svg viewBox="0 0 24 24"><path d="m6 6 12 12M18 6 6 18" /></svg>
        </button>
      </header>

      <button class="new-chat-btn" type="button" @click="emit('new-chat')">
        <span class="plus">+</span>
        <span>
          <strong>新建聊天</strong>
          <small>从一条新消息开始</small>
        </span>
      </button>

      <div class="drawer-section-title">
        <span>最近会话</span>
        <small>{{ sessions.length }} 个</small>
      </div>

      <div class="session-list">
        <div v-if="loading && !sessions.length" class="drawer-loading">
          <span class="mini-spinner" />
          正在加载会话…
        </div>
        <div v-else-if="!sessions.length" class="drawer-empty">
          还没有历史会话，点击上方开始新聊天。
        </div>
        <div
          v-for="session in orderedSessions"
          :key="session.sessionId"
          class="session-item"
          :class="{ active: session.sessionId === currentSessionId }"
          role="button"
          tabindex="0"
          @click="emit('select', session.sessionId)"
          @keydown.enter="emit('select', session.sessionId)"
          @keydown.space.prevent="emit('select', session.sessionId)"
        >
          <span class="session-icon">
            <svg viewBox="0 0 20 20"><path d="M4 5.2h12v8.6H9l-3.6 2.6v-2.6H4z" /></svg>
          </span>
          <span class="session-copy">
            <strong>{{ session.title || '新对话' }}</strong>
            <small>{{ session.messageCount || 0 }} 条消息 · {{ formatTime(session.updatedAt) }}</small>
          </span>
          <span v-if="session.pinned" class="pin-dot" title="已置顶" />
          <button
            class="more-btn"
            type="button"
            aria-label="会话操作"
            @click.stop="emit('more', session)"
          >
            <svg viewBox="0 0 20 20"><circle cx="4" cy="10" r="1.3" /><circle cx="10" cy="10" r="1.3" /><circle cx="16" cy="10" r="1.3" /></svg>
          </button>
        </div>
      </div>

      <footer class="drawer-foot">
        <button type="button" class="logout-btn" @click="emit('logout')">
          <svg viewBox="0 0 20 20"><path d="M8 4H4v12h4M12 6l4 4-4 4M7 10h9" /></svg>
          退出登录
        </button>
      </footer>
    </aside>
  </Transition>
</template>

<style scoped>
.drawer-backdrop {
  position: fixed;
  z-index: 70;
  inset: 0;
  background: rgba(5, 29, 27, 0.46);
  backdrop-filter: blur(2px);
}

.session-drawer {
  position: fixed;
  z-index: 71;
  top: 0;
  bottom: 0;
  left: 0;
  display: flex;
  width: min(88vw, 342px);
  flex-direction: column;
  overflow: hidden;
  border-radius: 0 24px 24px 0;
  background: var(--h5-surface);
  box-shadow: 18px 0 48px rgba(5, 37, 34, 0.24);
}

.drawer-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: calc(12px + var(--h5-safe-top)) 12px 10px 16px;
  border-bottom: 1px solid var(--h5-border);
  background: linear-gradient(180deg, #f3fbf9, #fff);
}

.brand-line {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 10px;
}

.brand-line div {
  display: flex;
  min-width: 0;
  flex-direction: column;
}

.brand-line strong {
  font-size: 16px;
  font-weight: 750;
}

.drawer-avatar {
  display: block;
  width: 42px;
  height: 42px;
  flex: none;
}

.brand-line span {
  overflow: hidden;
  color: var(--h5-text-3);
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.drawer-head .icon-btn svg,
.logout-btn svg,
.session-icon svg,
.more-btn svg {
  fill: none;
  stroke: currentColor;
  stroke-width: 1.7;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.drawer-head .icon-btn svg {
  width: 20px;
  height: 20px;
}

.new-chat-btn {
  display: flex;
  min-height: 62px;
  align-items: center;
  gap: 12px;
  margin: 14px 14px 10px;
  padding: 10px 12px;
  border: 1px solid rgba(15, 118, 110, 0.22);
  border-radius: 17px;
  background: linear-gradient(135deg, #e5f7f3, #f3fcf9);
  color: var(--h5-text);
  text-align: left;
}

.new-chat-btn .plus {
  display: inline-flex;
  width: 38px;
  height: 38px;
  flex: none;
  align-items: center;
  justify-content: center;
  border-radius: 13px;
  background: var(--h5-primary);
  color: #fff;
  font-size: 25px;
  line-height: 1;
  box-shadow: 0 6px 14px rgba(15, 118, 110, 0.22);
}

.new-chat-btn > span:last-child {
  display: flex;
  min-width: 0;
  flex-direction: column;
}

.new-chat-btn strong {
  font-size: 14px;
}

.new-chat-btn small {
  margin-top: 2px;
  color: var(--h5-text-3);
  font-size: 10.5px;
}

.drawer-section-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 9px 18px 6px;
  color: var(--h5-text-3);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.04em;
}

.drawer-section-title small {
  font-weight: 500;
}

.session-list {
  flex: 1;
  min-height: 0;
  padding: 2px 10px 12px;
  overflow-y: auto;
  overscroll-behavior: contain;
  -webkit-overflow-scrolling: touch;
}

.drawer-loading,
.drawer-empty {
  padding: 34px 18px;
  color: var(--h5-text-3);
  font-size: 12.5px;
  text-align: center;
}

.drawer-loading {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}

.mini-spinner {
  width: 15px;
  height: 15px;
  border: 2px solid var(--h5-border);
  border-top-color: var(--h5-primary);
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}

.session-item {
  position: relative;
  display: flex;
  width: 100%;
  min-height: 62px;
  align-items: center;
  gap: 9px;
  padding: 9px 6px 9px 8px;
  border: 0;
  border-radius: 14px;
  background: transparent;
  color: var(--h5-text);
  text-align: left;
}

.session-item:active,
.session-item.active {
  background: var(--h5-primary-mist);
}

.session-item.active {
  box-shadow: inset 3px 0 0 var(--h5-primary);
}

.session-icon {
  display: inline-flex;
  width: 34px;
  height: 34px;
  flex: none;
  align-items: center;
  justify-content: center;
  border-radius: 11px;
  background: var(--h5-surface-strong);
  color: var(--h5-primary);
}

.session-icon svg {
  width: 18px;
  height: 18px;
}

.session-copy {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
}

.session-copy strong {
  overflow: hidden;
  font-size: 13px;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.session-copy small {
  margin-top: 3px;
  overflow: hidden;
  color: var(--h5-text-3);
  font-size: 10.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pin-dot {
  width: 6px;
  height: 6px;
  flex: none;
  border-radius: 50%;
  background: var(--h5-accent);
}

.more-btn {
  display: inline-flex;
  width: 36px;
  height: 40px;
  flex: none;
  align-items: center;
  justify-content: center;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: var(--h5-text-3);
}

.more-btn svg {
  width: 19px;
  height: 19px;
}

.more-btn svg circle {
  fill: currentColor;
  stroke: none;
}

.drawer-foot {
  padding: 10px 14px calc(10px + var(--h5-safe-bottom));
  border-top: 1px solid var(--h5-border);
  background: var(--h5-surface-soft);
}

.logout-btn {
  display: flex;
  width: 100%;
  min-height: 44px;
  align-items: center;
  justify-content: center;
  gap: 8px;
  border: 0;
  border-radius: 13px;
  background: transparent;
  color: var(--h5-text-2);
  font-size: 13px;
}

.logout-btn svg {
  width: 18px;
  height: 18px;
}

.drawer-fade-enter-active,
.drawer-fade-leave-active,
.drawer-slide-enter-active,
.drawer-slide-leave-active {
  transition: opacity 220ms ease, transform 240ms cubic-bezier(0.2, 0.8, 0.2, 1);
}

.drawer-fade-enter-from,
.drawer-fade-leave-to {
  opacity: 0;
}

.drawer-slide-enter-from,
.drawer-slide-leave-to {
  transform: translateX(-104%);
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
