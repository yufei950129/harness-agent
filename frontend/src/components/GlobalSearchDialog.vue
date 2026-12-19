<template>
  <Teleport to="body">
    <Transition name="gs-fade">
      <div v-if="modelValue" class="gs-overlay" @mousedown.self="close">
        <section
          ref="panelRef"
          class="gs-panel"
          role="dialog"
          aria-modal="true"
          aria-label="全局搜索"
        >
          <header class="gs-head">
            <div class="gs-input-wrap">
              <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
                <circle cx="8.7" cy="8.7" r="5.2" stroke="currentColor" stroke-width="1.5" />
                <path d="m12.6 12.6 3.6 3.6" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" />
              </svg>
              <input
                ref="searchInput"
                v-model="query"
                type="search"
                placeholder="搜索任务或产物"
                aria-label="搜索任务或产物"
                @keydown="onKeydown"
              />
              <span v-if="loading" class="gs-spinner" aria-label="正在建立搜索索引" />
              <button
                v-if="query"
                class="gs-clear"
                type="button"
                title="清空"
                aria-label="清空搜索"
                @click="query = ''"
              >
                ×
              </button>
            </div>
          </header>

          <div class="gs-tabs">
            <div class="gs-tab-list" role="tablist" aria-label="搜索范围">
              <button
                v-for="tab in tabs"
                :key="tab.value"
                class="gs-tab"
                :class="{ active: activeTab === tab.value }"
                type="button"
                role="tab"
                :aria-selected="activeTab === tab.value"
                @click="activeTab = tab.value"
              >
                {{ tab.label }}
              </button>
            </div>
            <button
              class="gs-filter-toggle"
              :class="{ active: filterOpen }"
              type="button"
              :aria-expanded="filterOpen"
              @click="filterOpen = !filterOpen"
            >
              <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
                <path d="M3 5h14l-5.4 6.2v4.5l-3.2 1.5v-6L3 5Z" stroke="currentColor" stroke-width="1.45" stroke-linejoin="round" />
              </svg>
              筛选
            </button>
          </div>

          <div class="gs-body">
            <main class="gs-results" aria-live="polite">
              <div v-if="!normalizedQuery" class="gs-empty">
                <svg class="gs-empty-icon" viewBox="0 0 72 72" fill="none" aria-hidden="true">
                  <circle cx="31" cy="31" r="17" stroke="currentColor" stroke-width="3" />
                  <path d="m44 44 13 13" stroke="currentColor" stroke-width="3" stroke-linecap="round" />
                  <path d="M28.5 25.7c.8-2 2.6-3.2 4.8-3.2 2.9 0 5 1.8 5 4.2 0 2-1.1 3.2-3.4 4.5-1.2.7-1.7 1.5-1.7 2.8" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" />
                  <circle cx="33.1" cy="39.2" r="1.6" fill="currentColor" />
                </svg>
                <p>{{ loading ? '正在建立搜索索引…' : '输入关键字进行检索' }}</p>
              </div>

              <div v-else-if="!displayResults.length" class="gs-empty">
                <div class="gs-no-result-icon">
                  <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
                    <circle cx="8.7" cy="8.7" r="5.2" stroke="currentColor" stroke-width="1.5" />
                    <path d="m12.6 12.6 3.6 3.6" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" />
                  </svg>
                </div>
                <p>没有找到与「{{ query.trim() }}」匹配的内容</p>
              </div>

              <div v-else class="gs-result-list">
                <template v-for="(item, index) in displayResults" :key="item.id">
                  <div v-if="item.section" class="gs-section-title">{{ item.section }}</div>
                  <button
                    class="gs-result"
                    :class="{ selected: selectedIndex === index }"
                    type="button"
                    @mouseenter="selectedIndex = index"
                    @click="activate(item)"
                  >
                    <span class="gs-result-icon" :class="item.kind">
                      <svg v-if="item.kind === 'task'" viewBox="0 0 20 20" fill="none" aria-hidden="true">
                        <path d="M17 9.5a6.8 6.8 0 0 1-6.8 6.8H4l1.8-2.2A6.8 6.8 0 1 1 17 9.5Z" stroke="currentColor" stroke-width="1.5" stroke-linejoin="round" />
                        <path d="M7 8h6M7 11h4" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" />
                      </svg>
                      <svg v-else viewBox="0 0 20 20" fill="none" aria-hidden="true">
                        <path d="M5 2.8h6l4 4v10.4H5V2.8Z" stroke="currentColor" stroke-width="1.5" stroke-linejoin="round" />
                        <path d="M11 2.8v4h4" stroke="currentColor" stroke-width="1.5" stroke-linejoin="round" />
                      </svg>
                    </span>
                    <span class="gs-result-main">
                      <span class="gs-result-title">{{ item.title }}</span>
                      <span class="gs-result-meta">{{ item.subtitle }}</span>
                    </span>
                    <span v-if="item.kind === 'artifact'" class="gs-type-badge">{{ item.typeLabel }}</span>
                    <span class="gs-enter-hint">↵</span>
                  </button>
                </template>
              </div>
            </main>

            <aside v-if="filterOpen" class="gs-filters" aria-label="产物类型筛选">
              <div class="gs-filter-title">产物类型</div>
              <label
                v-for="filter in artifactFilters"
                :key="filter.value"
                class="gs-filter-item"
              >
                <input
                  type="checkbox"
                  :checked="artifactTypes.includes(filter.value)"
                  @change="toggleArtifactType(filter.value)"
                />
                <span>{{ filter.label }}</span>
              </label>
            </aside>
          </div>

          <footer class="gs-foot">
            <span><kbd>↑</kbd><kbd>↓</kbd> 上下切换</span>
            <span><kbd>Enter</kbd> 打开</span>
            <span><kbd>Alt</kbd> + <kbd>1/2/3</kbd> 切换类别</span>
            <span><kbd>Esc</kbd> 关闭窗口</span>
          </footer>
        </section>
      </div>
    </Transition>
  </Teleport>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { listChanges, type FileChange } from '@/api/change'
import { getTrajectory, type SessionSummary } from '@/api/trajectory'
import { useHarnessStore } from '@/stores/harness'

type SearchTab = 'all' | 'tasks' | 'artifacts'
type ArtifactType =
  | 'word'
  | 'pdf'
  | 'ppt'
  | 'html'
  | 'markdown'
  | 'code'
  | 'image'
  | 'video'
  | 'table'
  | 'other'

interface TaskEntry {
  session: SessionSummary
  workspaceName: string
}

interface ArtifactEntry {
  id: string
  path: string
  name: string
  sessionId: string
  sessionTitle: string
  workspaceName: string
  updatedAt: number
  type: ArtifactType
}

interface SearchResult {
  id: string
  kind: 'task' | 'artifact'
  title: string
  subtitle: string
  sessionId: string
  path?: string
  typeLabel?: string
  section?: string
}

const props = defineProps<{
  modelValue: boolean
  sessions: SessionSummary[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
}>()

const router = useRouter()
const harness = useHarnessStore()
const panelRef = ref<HTMLElement>()
const searchInput = ref<HTMLInputElement>()
const query = ref('')
const activeTab = ref<SearchTab>('all')
const filterOpen = ref(true)
const selectedIndex = ref(0)
const loading = ref(false)
const taskEntries = ref<TaskEntry[]>([])
const taskText = reactive(new Map<string, string>())
const artifactEntries = ref<ArtifactEntry[]>([])

const tabs: Array<{ value: SearchTab; label: string }> = [
  { value: 'all', label: '全部' },
  { value: 'tasks', label: '任务' },
  { value: 'artifacts', label: '产物' },
]

const artifactFilters: Array<{ value: ArtifactType; label: string }> = [
  { value: 'word', label: 'Word' },
  { value: 'pdf', label: 'PDF' },
  { value: 'ppt', label: 'PPT' },
  { value: 'html', label: 'HTML' },
  { value: 'markdown', label: 'Markdown' },
  { value: 'code', label: '代码文件' },
  { value: 'image', label: '图片' },
  { value: 'video', label: '视频' },
  { value: 'table', label: '表格' },
  { value: 'other', label: '其他' },
]

const artifactTypes = ref<ArtifactType[]>([])
const normalizedQuery = computed(() => query.value.trim().toLocaleLowerCase())

const taskResults = computed<SearchResult[]>(() => {
  const q = normalizedQuery.value
  if (!q) return []
  return taskEntries.value
    .filter(({ session, workspaceName }) => {
      const messageText = taskText.get(session.sessionId) ?? ''
      return (
        session.title.toLocaleLowerCase().includes(q) ||
        workspaceName.toLocaleLowerCase().includes(q) ||
        messageText.includes(q)
      )
    })
    .slice(0, 30)
    .map(({ session, workspaceName }) => ({
      id: `task-${session.sessionId}`,
      kind: 'task' as const,
      title: session.title,
      subtitle: `${workspaceName} · ${formatRelativeTime(session.updatedAt)}`,
      sessionId: session.sessionId,
    }))
})

const artifactResults = computed<SearchResult[]>(() => {
  const q = normalizedQuery.value
  if (!q) return []
  return artifactEntries.value
    .filter((artifact) => {
      const typeMatches =
        artifactTypes.value.length === 0
          ? artifact.type !== 'code'
          : artifactTypes.value.includes(artifact.type)
      if (!typeMatches) return false
      return (
        artifact.name.toLocaleLowerCase().includes(q) ||
        artifact.path.toLocaleLowerCase().includes(q) ||
        artifact.sessionTitle.toLocaleLowerCase().includes(q)
      )
    })
    .sort((a, b) => b.updatedAt - a.updatedAt)
    .slice(0, 50)
    .map((artifact) => ({
      id: `artifact-${artifact.id}`,
      kind: 'artifact' as const,
      title: artifact.name,
      subtitle: `${artifactTypeLabel(artifact.type)} · ${artifact.sessionTitle}`,
      sessionId: artifact.sessionId,
      path: artifact.path,
      typeLabel: artifactTypeLabel(artifact.type),
    }))
})

const displayResults = computed<SearchResult[]>(() => {
  if (activeTab.value === 'tasks') return taskResults.value
  if (activeTab.value === 'artifacts') return artifactResults.value

  return [
    ...taskResults.value.map((item, index) => ({
      ...item,
      section: index === 0 ? `任务 · ${taskResults.value.length}` : undefined,
    })),
    ...artifactResults.value.map((item, index) => ({
      ...item,
      section: index === 0 ? `产物 · ${artifactResults.value.length}` : undefined,
    })),
  ]
})

let loadToken = 0
let previousBodyOverflow = ''

watch(
  () => props.modelValue,
  async (open) => {
    if (!open) {
      loadToken += 1
      document.body.style.overflow = previousBodyOverflow
      return
    }

    previousBodyOverflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    query.value = ''
    activeTab.value = 'all'
    artifactTypes.value = []
    selectedIndex.value = 0
    await nextTick()
    searchInput.value?.focus()
    void loadIndex(++loadToken)
  },
)

watch([normalizedQuery, activeTab, artifactTypes], () => {
  selectedIndex.value = 0
})

watch(
  () => displayResults.value.length,
  (length) => {
    if (!length) {
      selectedIndex.value = 0
    } else if (selectedIndex.value >= length) {
      selectedIndex.value = length - 1
    }
  },
)

onBeforeUnmount(() => {
  loadToken += 1
  document.body.style.overflow = previousBodyOverflow
})

async function loadIndex(token: number) {
  loading.value = true
  taskEntries.value = props.sessions.map((session) => ({
    session,
    workspaceName: session.workspaceName || workspaceName(session.workspace ?? ''),
  }))
  taskText.clear()
  artifactEntries.value = []

  const sessions = [...props.sessions]
  const artifacts = new Map<string, ArtifactEntry>()
  let cursor = 0

  async function worker() {
    while (cursor < sessions.length && token === loadToken) {
      const session = sessions[cursor]
      cursor += 1
      const [trajectory, changes] = await Promise.all([
        getTrajectory(session.sessionId).catch(() => []),
        listChanges(session.sessionId).catch(() => [] as FileChange[]),
      ])
      if (token !== loadToken) return

      const messageText = trajectory
        .filter(
          (record) =>
            record.type === 'message' &&
            (record.source === 'user' || record.source === 'assistant'),
        )
        .map((record) => String(record.data?.text ?? ''))
        .join('\n')
        .toLocaleLowerCase()
      taskText.set(session.sessionId, messageText)

      const workspace = workspaceName(session.workspace ?? '')
      for (const change of changes) {
        if (isInternalPath(change.path)) continue
        const key = `${session.sessionId}:${change.path}`
        const type = artifactTypeOf(change.path)
        artifacts.set(key, {
          id: key,
          path: change.path,
          name: fileName(change.path),
          sessionId: session.sessionId,
          sessionTitle: session.title,
          workspaceName: workspace,
          updatedAt: change.timestamp || session.updatedAt,
          type,
        })
      }
      artifactEntries.value = [...artifacts.values()]
    }
  }

  const workers = Array.from({ length: Math.min(4, sessions.length) }, () => worker())
  await Promise.all(workers)
  if (token === loadToken) loading.value = false
}

function close() {
  emit('update:modelValue', false)
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape') {
    event.preventDefault()
    close()
    return
  }
  if (event.altKey && ['1', '2', '3'].includes(event.key)) {
    event.preventDefault()
    activeTab.value = tabs[Number(event.key) - 1].value
    return
  }
  if (!displayResults.value.length) return
  if (event.key === 'ArrowDown') {
    event.preventDefault()
    selectedIndex.value = (selectedIndex.value + 1) % displayResults.value.length
    scrollSelectedIntoView()
  } else if (event.key === 'ArrowUp') {
    event.preventDefault()
    selectedIndex.value =
      (selectedIndex.value - 1 + displayResults.value.length) %
      displayResults.value.length
    scrollSelectedIntoView()
  } else if (event.key === 'Enter') {
    event.preventDefault()
    const item = displayResults.value[selectedIndex.value]
    if (item) void activate(item)
  }
}

async function scrollSelectedIntoView() {
  await nextTick()
  panelRef.value
    ?.querySelector<HTMLElement>('.gs-result.selected')
    ?.scrollIntoView({ block: 'nearest' })
}

async function activate(item: SearchResult) {
  const queryParams: Record<string, string> = { sessionId: item.sessionId }
  if (item.kind === 'artifact' && item.path) queryParams.previewPath = item.path
  close()
  await router.push({ path: '/', query: queryParams })
}

function toggleArtifactType(type: ArtifactType) {
  artifactTypes.value = artifactTypes.value.includes(type)
    ? artifactTypes.value.filter((item) => item !== type)
    : [...artifactTypes.value, type]
}

function workspaceName(path: string) {
  if (!path) return '默认工作区'
  const normalized = normalizeWorkspacePath(path)
  const group = harness.groups.find(
    (item) => normalizeWorkspacePath(item.workspaceDir) === normalized,
  )
  if (group) return group.name
  if (
    normalized === 'workspace' ||
    normalized.endsWith('/workspace') ||
    normalized.endsWith('/.agentscope/workspace')
  ) {
    return '默认工作区'
  }
  const trimmed = path.replace(/[\\/]+$/, '')
  const index = Math.max(trimmed.lastIndexOf('\\'), trimmed.lastIndexOf('/'))
  const base = index >= 0 ? trimmed.slice(index + 1) || trimmed : trimmed
  return /^[0-9a-f]{8}-[0-9a-f-]{20,}$/i.test(base) ? '工作空间' : base
}

function normalizeWorkspacePath(path: string) {
  return (path || '')
    .replace(/\\/g, '/')
    .replace(/\/+$/, '')
    .toLocaleLowerCase()
}

function fileName(path: string) {
  return path.split(/[\\/]/).pop() ?? path
}

function extensionOf(path: string) {
  const name = fileName(path)
  const dot = name.lastIndexOf('.')
  return dot >= 0 ? name.slice(dot + 1).toLocaleLowerCase() : ''
}

function artifactTypeOf(path: string): ArtifactType {
  const extension = extensionOf(path)
  if (['doc', 'docx', 'odt', 'rtf'].includes(extension)) return 'word'
  if (extension === 'pdf') return 'pdf'
  if (['ppt', 'pptx', 'odp'].includes(extension)) return 'ppt'
  if (['html', 'htm'].includes(extension)) return 'html'
  if (['md', 'markdown'].includes(extension)) return 'markdown'
  if (
    [
      'js', 'ts', 'jsx', 'tsx', 'vue', 'java', 'py', 'go', 'rs', 'c', 'cpp',
      'h', 'css', 'scss', 'sql', 'sh', 'bat', 'ps1', 'json', 'xml', 'yml', 'yaml',
    ].includes(extension)
  ) {
    return 'code'
  }
  if (['png', 'jpg', 'jpeg', 'gif', 'webp', 'bmp', 'svg', 'ico'].includes(extension)) {
    return 'image'
  }
  if (['mp4', 'webm', 'mov', 'avi', 'mkv', 'mp3', 'wav', 'm4a'].includes(extension)) {
    return 'video'
  }
  if (['xls', 'xlsx', 'ods', 'csv', 'tsv'].includes(extension)) return 'table'
  return 'other'
}

function artifactTypeLabel(type: ArtifactType) {
  return artifactFilters.find((filter) => filter.value === type)?.label ?? '其他'
}

function isInternalPath(path: string) {
  const normalized = path.replace(/\\/g, '/')
  return (
    normalized.includes('/.agentscope/') ||
    normalized.includes('/.git/') ||
    normalized.includes('/node_modules/') ||
    normalized.startsWith('.agentscope/')
  )
}

function formatRelativeTime(timestamp: number) {
  if (!timestamp) return ''
  const diff = Math.max(0, Date.now() - timestamp)
  const minute = 60_000
  const hour = 60 * minute
  const day = 24 * hour
  if (diff < minute) return '刚刚'
  if (diff < hour) return `${Math.floor(diff / minute)} 分钟前`
  if (diff < day) return `${Math.floor(diff / hour)} 小时前`
  if (diff < 7 * day) return `${Math.floor(diff / day)} 天前`
  const date = new Date(timestamp)
  return `${date.getMonth() + 1} 月 ${date.getDate()} 日`
}
</script>

<style scoped>
.gs-overlay {
  position: fixed;
  inset: 0;
  z-index: 3000;
  display: flex;
  align-items: flex-start;
  justify-content: center;
  padding: 92px 24px 24px;
  background: rgba(17, 24, 39, 0.18);
  backdrop-filter: blur(3px);
}

.gs-panel {
  display: flex;
  width: min(840px, calc(100vw - 48px));
  height: min(610px, calc(100vh - 116px));
  min-height: 420px;
  flex-direction: column;
  overflow: hidden;
  border: 1px solid rgba(255, 255, 255, 0.9);
  border-radius: 18px;
  background: #fff;
  box-shadow:
    0 30px 80px rgba(15, 23, 42, 0.2),
    0 8px 24px rgba(15, 23, 42, 0.08);
  color: var(--text-1);
  font-family: var(--hg-font);
}

.gs-head {
  flex: none;
  padding: 14px 16px 10px;
  background: #fbfbfc;
}

.gs-input-wrap {
  position: relative;
  display: flex;
  align-items: center;
}

.gs-input-wrap > svg {
  position: absolute;
  left: 14px;
  width: 18px;
  height: 18px;
  color: var(--text-3);
  pointer-events: none;
}

.gs-input-wrap input {
  width: 100%;
  height: 44px;
  padding: 0 76px 0 43px;
  border: 1px solid #e3e5e8;
  border-radius: 10px;
  outline: none;
  background: #fff;
  color: var(--text-1);
  font: inherit;
  font-size: 14px;
  transition:
    border-color 150ms ease,
    box-shadow 150ms ease;
}

.gs-input-wrap input::placeholder {
  color: #a7adb6;
}

.gs-input-wrap input:focus {
  border-color: #b8c4c1;
  box-shadow: 0 0 0 3px rgba(15, 118, 110, 0.07);
}

.gs-input-wrap input::-webkit-search-cancel-button {
  display: none;
}

.gs-clear {
  position: absolute;
  right: 13px;
  display: grid;
  width: 24px;
  height: 24px;
  place-items: center;
  padding: 0;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--text-3);
  font: inherit;
  font-size: 18px;
  cursor: pointer;
}

.gs-clear:hover {
  background: #eef0f2;
  color: var(--text-1);
}

.gs-spinner {
  position: absolute;
  right: 44px;
  width: 15px;
  height: 15px;
  border: 1.5px solid #d7dbdf;
  border-top-color: var(--brand);
  border-radius: 50%;
  animation: gs-spin 0.8s linear infinite;
}

.gs-tabs {
  display: flex;
  height: 44px;
  flex: none;
  align-items: center;
  justify-content: space-between;
  padding: 0 16px;
  border-bottom: 1px solid #eceef1;
  background: #fff;
}

.gs-tab-list {
  display: flex;
  height: 100%;
  align-items: stretch;
  gap: 20px;
}

.gs-tab {
  position: relative;
  padding: 0 3px;
  border: 0;
  background: transparent;
  color: var(--text-2);
  font: inherit;
  font-size: 13px;
  cursor: pointer;
}

.gs-tab::after {
  position: absolute;
  right: 0;
  bottom: 0;
  left: 0;
  height: 2px;
  border-radius: 2px 2px 0 0;
  background: transparent;
  content: '';
}

.gs-tab:hover {
  color: var(--text-1);
}

.gs-tab.active {
  color: var(--text-1);
  font-weight: 600;
}

.gs-tab.active::after {
  background: var(--brand);
}

.gs-filter-toggle {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 7px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--text-2);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}

.gs-filter-toggle svg {
  width: 16px;
  height: 16px;
}

.gs-filter-toggle:hover,
.gs-filter-toggle.active {
  background: #f3f5f5;
  color: var(--text-1);
}

.gs-body {
  display: flex;
  min-height: 0;
  flex: 1;
}

.gs-results {
  min-width: 0;
  flex: 1;
  overflow: auto;
  overscroll-behavior: contain;
}

.gs-empty {
  display: flex;
  height: 100%;
  min-height: 260px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 14px;
  color: #c7cbd1;
}

.gs-empty-icon {
  width: 72px;
  height: 72px;
}

.gs-empty p {
  margin: 0;
  color: #b1b6be;
  font-size: 13px;
}

.gs-no-result-icon {
  display: grid;
  width: 48px;
  height: 48px;
  place-items: center;
  border-radius: 50%;
  background: #f6f7f8;
  color: #bfc4cb;
}

.gs-no-result-icon svg {
  width: 22px;
  height: 22px;
}

.gs-result-list {
  padding: 8px 10px 14px;
}

.gs-section-title {
  padding: 10px 10px 6px;
  color: var(--text-3);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.03em;
}

.gs-result {
  display: flex;
  width: 100%;
  min-width: 0;
  align-items: center;
  gap: 11px;
  padding: 10px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--text-1);
  text-align: left;
  font: inherit;
  cursor: pointer;
}

.gs-result:hover,
.gs-result.selected {
  background: #f3f7f6;
}

.gs-result-icon {
  display: grid;
  width: 34px;
  height: 34px;
  flex: none;
  place-items: center;
  border-radius: 9px;
  background: #eef7f5;
  color: var(--brand);
}

.gs-result-icon.artifact {
  background: #f2f4f7;
  color: #667085;
}

.gs-result-icon svg {
  width: 18px;
  height: 18px;
}

.gs-result-main {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  gap: 3px;
}

.gs-result-title,
.gs-result-meta {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.gs-result-title {
  font-size: 13px;
  font-weight: 500;
}

.gs-result-meta {
  color: var(--text-3);
  font-size: 11.5px;
}

.gs-type-badge {
  flex: none;
  padding: 2px 7px;
  border-radius: 5px;
  background: #f4f5f7;
  color: #7a828d;
  font-size: 10.5px;
}

.gs-enter-hint {
  width: 18px;
  flex: none;
  color: #b8bdc4;
  font-size: 13px;
  text-align: center;
  opacity: 0;
}

.gs-result.selected .gs-enter-hint {
  opacity: 1;
}

.gs-filters {
  width: 230px;
  flex: none;
  overflow: auto;
  padding: 20px 20px 24px;
  border-left: 1px solid #eceef1;
  background: #fff;
}

.gs-filter-title {
  margin-bottom: 13px;
  color: var(--text-3);
  font-size: 11.5px;
}

.gs-filter-item {
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 34px;
  color: var(--text-2);
  font-size: 13px;
  cursor: pointer;
}

.gs-filter-item input {
  width: 16px;
  height: 16px;
  margin: 0;
  accent-color: var(--brand);
  cursor: pointer;
}

.gs-foot {
  display: flex;
  height: 38px;
  flex: none;
  align-items: center;
  gap: 20px;
  padding: 0 18px;
  border-top: 1px solid #eceef1;
  background: #fafbfb;
  color: #9aa1aa;
  font-size: 10.5px;
}

.gs-foot span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  white-space: nowrap;
}

.gs-foot kbd {
  min-width: 18px;
  padding: 1px 4px;
  border: 1px solid #dcdfe3;
  border-radius: 4px;
  background: #fff;
  color: #8b929b;
  font: inherit;
  text-align: center;
}

.gs-fade-enter-active,
.gs-fade-leave-active {
  transition: opacity 140ms ease;
}

.gs-fade-enter-active .gs-panel,
.gs-fade-leave-active .gs-panel {
  transition:
    opacity 140ms ease,
    transform 140ms ease;
}

.gs-fade-enter-from,
.gs-fade-leave-to {
  opacity: 0;
}

.gs-fade-enter-from .gs-panel,
.gs-fade-leave-to .gs-panel {
  opacity: 0;
  transform: translateY(-8px) scale(0.985);
}

@keyframes gs-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 760px) {
  .gs-overlay {
    padding: 16px 12px;
  }

  .gs-panel {
    width: calc(100vw - 24px);
    height: calc(100vh - 32px);
  }

  .gs-filters {
    position: absolute;
    right: 12px;
    width: 210px;
    max-height: 60%;
    border: 1px solid #e4e7ea;
    border-radius: 10px;
    box-shadow: 0 12px 30px rgba(15, 23, 42, 0.12);
  }

  .gs-foot span:nth-child(3) {
    display: none;
  }
}
</style>
