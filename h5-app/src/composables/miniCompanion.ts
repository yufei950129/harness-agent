import { computed, ref, watch } from 'vue'

export type CompanionVariant = 'codex' | 'dewey' | 'fatfish' | 'fireball' | 'hoots' | 'rocky'

export interface CompanionOption {
  id: string
  name: string
  description: string
  variant: CompanionVariant
  custom?: boolean
}

const COMPANION_STORAGE_KEY = 'harness-mini-companion'
const CUSTOM_COMPANIONS_STORAGE_KEY = 'harness-custom-companions'
const COMPANION_VISIBLE_STORAGE_KEY = 'harness-mini-companion-visible'
const COMPANION_DEFAULT_VERSION_KEY = 'harness-mini-companion-default-version'
const DEFAULT_COMPANION_ID = 'fatfish'
const COMPANION_DEFAULT_VERSION = 'fatfish'

export const defaultCompanions: CompanionOption[] = [
  {
    id: 'codex',
    name: 'Codex',
    description: '专注、可靠的经典智能伙伴',
    variant: 'codex',
  },
  {
    id: 'dewey',
    name: 'Dewey',
    description: '陪伴你保持专注与平静',
    variant: 'dewey',
  },
  {
    id: 'fatfish',
    name: '肥鱼',
    description: '在大海里自在游动，陪你轻松向前',
    variant: 'fatfish',
  },
  {
    id: 'fireball',
    name: 'Fireball',
    description: '快速迭代，保持热情',
    variant: 'fireball',
  },
  {
    id: 'hoots',
    name: 'Hoots',
    description: '敏锐细致地打磨每一步',
    variant: 'hoots',
  },
  {
    id: 'rocky',
    name: 'Rocky',
    description: '面对复杂任务也稳如磐石',
    variant: 'rocky',
  },
]

function readStoredValue(key: string, fallback: string) {
  try {
    return localStorage.getItem(key) || fallback
  } catch {
    return fallback
  }
}

function readInitialCompanionId() {
  try {
    const storedId = localStorage.getItem(COMPANION_STORAGE_KEY) || ''
    const defaultVersion = localStorage.getItem(COMPANION_DEFAULT_VERSION_KEY) || ''
    if (defaultVersion !== COMPANION_DEFAULT_VERSION) {
      // 旧版本会把默认的 Codex 自动写入本地缓存；首次升级时切换到新的默认肥鱼。
      const migratedId = !storedId || storedId === 'codex' ? DEFAULT_COMPANION_ID : storedId
      localStorage.setItem(COMPANION_DEFAULT_VERSION_KEY, COMPANION_DEFAULT_VERSION)
      return migratedId
    }
    return storedId || DEFAULT_COMPANION_ID
  } catch {
    return DEFAULT_COMPANION_ID
  }
}

function readCustomCompanions(): CompanionOption[] {
  try {
    const raw = localStorage.getItem(CUSTOM_COMPANIONS_STORAGE_KEY)
    if (!raw) return []
    const parsed = JSON.parse(raw) as CompanionOption[]
    return Array.isArray(parsed)
      ? parsed.filter(
          (item) =>
            item &&
            typeof item.id === 'string' &&
            typeof item.name === 'string' &&
            typeof item.description === 'string' &&
            ['codex', 'dewey', 'fatfish', 'fireball', 'hoots', 'rocky'].includes(item.variant),
        )
      : []
  } catch {
    return []
  }
}

const companions = ref<CompanionOption[]>([...defaultCompanions, ...readCustomCompanions()])
const selectedCompanionId = ref(readInitialCompanionId())
const companionVisible = ref(readStoredValue(COMPANION_VISIBLE_STORAGE_KEY, 'true') !== 'false')
// 全局朗读状态：回答朗读时让迷你智能体同步做出“阅读说话”的动作。
const companionSpeaking = ref(false)

if (!companions.value.some((item) => item.id === selectedCompanionId.value)) {
  selectedCompanionId.value = DEFAULT_COMPANION_ID
}

const activeCompanion = computed(() =>
  companions.value.find((companion) => companion.id === selectedCompanionId.value),
)

/** 重新读取桌面端与 H5 共享的迷你智能体配置。 */
export function refreshMiniCompanion() {
  companions.value = [...defaultCompanions, ...readCustomCompanions()]
  selectedCompanionId.value = readInitialCompanionId()
  if (!companions.value.some((item) => item.id === selectedCompanionId.value)) {
    selectedCompanionId.value = DEFAULT_COMPANION_ID
  }
}

if (typeof window !== 'undefined') {
  window.addEventListener('storage', (event) => {
    if (
      event.key === COMPANION_STORAGE_KEY ||
      event.key === CUSTOM_COMPANIONS_STORAGE_KEY ||
      event.key === COMPANION_DEFAULT_VERSION_KEY
    ) {
      refreshMiniCompanion()
    }
  })
}

function selectCompanion(id: string) {
  if (id === 'none' || companions.value.some((item) => item.id === id)) {
    selectedCompanionId.value = id
  }
}

function cycleCompanion() {
  if (!companions.value.length) return
  const currentIndex = companions.value.findIndex(
    (item) => item.id === selectedCompanionId.value,
  )
  const nextIndex =
    currentIndex < 0 || currentIndex === companions.value.length - 1 ? 0 : currentIndex + 1
  selectedCompanionId.value = companions.value[nextIndex].id
}

function addCompanion(companion: CompanionOption) {
  companions.value.push(companion)
  selectedCompanionId.value = companion.id
  companionVisible.value = true
}

function setCompanionVisible(visible: boolean) {
  companionVisible.value = visible
}

function setCompanionSpeaking(speaking: boolean) {
  companionSpeaking.value = speaking
}

watch(
  selectedCompanionId,
  (id) => {
    try {
      localStorage.setItem(COMPANION_STORAGE_KEY, id)
    } catch {
      // 本地存储不可用时仍保留当前页面内的选择。
    }
  },
  { immediate: true },
)

watch(
  companionVisible,
  (visible) => {
    try {
      localStorage.setItem(COMPANION_VISIBLE_STORAGE_KEY, String(visible))
    } catch {
      // 本地存储不可用时仍保留当前页面内的状态。
    }
  },
  { immediate: true },
)

watch(
  companions,
  (items) => {
    try {
      localStorage.setItem(
        CUSTOM_COMPANIONS_STORAGE_KEY,
        JSON.stringify(items.filter((item) => item.custom)),
      )
    } catch {
      // 本地存储不可用时不影响本次页面操作。
    }
  },
  { deep: true },
)

export function useMiniCompanion() {
  return {
    companions,
    selectedCompanionId,
    companionVisible,
    companionSpeaking,
    activeCompanion,
    addCompanion,
    cycleCompanion,
    selectCompanion,
    setCompanionVisible,
    setCompanionSpeaking,
  }
}
