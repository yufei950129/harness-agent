import { reactive, watch } from 'vue'

export type NotificationMode = 'always' | 'unfocused' | 'never'
export type NotificationSound = 'default' | 'soft' | 'off'

export interface NotificationSettings {
  turnCompleteMode: NotificationMode
  permissionNotifications: boolean
  questionNotifications: boolean
  companionNotifications: boolean
  sound: NotificationSound
}

const STORAGE_KEY = 'harness-notification-settings'
const defaults: NotificationSettings = {
  turnCompleteMode: 'unfocused',
  permissionNotifications: true,
  questionNotifications: true,
  companionNotifications: true,
  sound: 'default',
}

function load(): NotificationSettings {
  try {
    const value = JSON.parse(localStorage.getItem(STORAGE_KEY) || '{}') as Partial<NotificationSettings>
    return { ...defaults, ...value }
  } catch {
    return { ...defaults }
  }
}

export const notificationSettings = reactive<NotificationSettings>(load())

watch(
  notificationSettings,
  (value) => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(value))
    } catch {
      // 本地存储不可用时仍保留当前会话内设置。
    }
  },
  { deep: true },
)

export async function requestNotificationPermission() {
  if (!('Notification' in window)) return 'unsupported'
  if (Notification.permission === 'granted') return 'granted'
  if (Notification.permission === 'denied') return 'denied'
  return Notification.requestPermission()
}

export function desktopNotificationsAllowed(mode: NotificationMode) {
  if (mode === 'never' || !('Notification' in window)) return false
  if (mode === 'unfocused' && document.hasFocus()) return false
  return Notification.permission === 'granted'
}

export function notifyDesktop(title: string, body: string, tag: string) {
  if (!('Notification' in window) || Notification.permission !== 'granted') return
  try {
    const notification = new Notification(title, {
      body,
      tag,
      silent: notificationSettings.sound === 'off',
    })
    notification.onclick = () => {
      window.focus()
      notification.close()
    }
  } catch {
    // 某些浏览器环境不支持直接构造 Notification。
  }
  playNotificationSound()
}

export function playNotificationSound() {
  if (notificationSettings.sound === 'off') return
  try {
    const AudioContextClass =
      window.AudioContext ||
      (window as typeof window & { webkitAudioContext?: typeof AudioContext }).webkitAudioContext
    if (!AudioContextClass) return
    const context = new AudioContextClass()
    const oscillator = context.createOscillator()
    const gain = context.createGain()
    oscillator.type = notificationSettings.sound === 'soft' ? 'sine' : 'triangle'
    oscillator.frequency.value = notificationSettings.sound === 'soft' ? 620 : 760
    gain.gain.setValueAtTime(0.0001, context.currentTime)
    gain.gain.exponentialRampToValueAtTime(0.12, context.currentTime + 0.01)
    gain.gain.exponentialRampToValueAtTime(0.0001, context.currentTime + 0.18)
    oscillator.connect(gain)
    gain.connect(context.destination)
    oscillator.start()
    oscillator.stop(context.currentTime + 0.2)
    oscillator.addEventListener('ended', () => void context.close())
  } catch {
    // 浏览器可能因自动播放策略阻止声音。
  }
}
