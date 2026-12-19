<template>
  <el-dialog
    v-model="visible"
    title="从我的文档选择"
    width="min(720px, 92vw)"
    append-to-body
    class="my-doc-picker-dialog"
    @open="onOpen"
  >
    <div class="picker-toolbar">
      <div class="picker-heading">
        <strong>我的文档</strong>
        <span>{{ total }} 份可添加</span>
      </div>
      <el-input
        v-model="keyword"
        class="picker-search"
        :prefix-icon="Search"
        clearable
        placeholder="搜索文档名称"
        @input="onSearchInput"
        @clear="onSearchClear"
      />
    </div>

    <div v-if="items.length" class="picker-list" :class="{ loading }">
      <div
        v-for="doc in items"
        :key="doc.id"
        class="picker-row"
        :class="{
          selected: isSelected(doc.id),
          disabled: isDisabled(doc),
        }"
        role="button"
        tabindex="0"
        @click="toggleSelection(doc)"
        @keydown.enter.prevent="toggleSelection(doc)"
        @keydown.space.prevent="toggleSelection(doc)"
      >
        <el-checkbox
          :model-value="isSelected(doc.id)"
          :disabled="isDisabled(doc)"
          @click.stop
          @change="toggleSelection(doc)"
        />
        <span class="picker-file-badge">{{ fileLabel(doc.name) }}</span>
        <div class="picker-row-info">
          <span class="picker-row-name" :title="doc.name">{{ doc.name }}</span>
          <span class="picker-row-meta">
            {{ sourceLabel(doc) }} · {{ formatBytes(doc.sizeBytes) }} · 修改于 {{ formatDate(doc.updatedAt) }}
          </span>
        </div>
        <span v-if="isExcluded(doc)" class="picker-tag">已添加</span>
        <span v-else-if="isSelected(doc.id)" class="picker-tag selected">已选择</span>
      </div>
    </div>

    <div v-else-if="loading" class="picker-empty">
      <el-icon class="picker-spin"><Refresh /></el-icon>
      <span>正在加载文档…</span>
    </div>

    <div v-else class="picker-empty">
      <el-icon><Document /></el-icon>
      <strong>{{ appliedKeyword ? '没有找到匹配的文档' : '还没有保存任何文档' }}</strong>
      <span>
        {{
          appliedKeyword
            ? '换一个关键词试试。'
            : '个人文档库中还没有文件。'
        }}
      </span>
    </div>

    <ListPager
      v-if="total > 0"
      v-model:page="page"
      v-model:limit="pageSize"
      :total="total"
    />

    <template #footer>
      <div class="picker-footer">
        <span class="picker-selection-count">
          已选择 {{ selected.length }} / {{ maxSelectable }} 份
        </span>
        <div class="picker-footer-actions">
          <el-button @click="visible = false">取消</el-button>
          <el-button
            type="primary"
            :disabled="!selected.length"
            @click="confirmSelection"
          >
            添加到对话
          </el-button>
        </div>
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import { Document, Refresh, Search } from '@element-plus/icons-vue'
import { listMyDocuments, type MyDocument } from '@/api/myDocument'
import ListPager from '@/components/ListPager.vue'

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    maxSelectable: number
    excludedKeys?: string[]
  }>(),
  {
    excludedKeys: () => [],
  },
)

const emit = defineEmits<{
  (event: 'update:modelValue', value: boolean): void
  (event: 'confirm', documents: MyDocument[]): void
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})
const items = ref<MyDocument[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const keyword = ref('')
const appliedKeyword = ref('')
const loading = ref(false)
const selected = ref<MyDocument[]>([])
let searchTimer: ReturnType<typeof setTimeout> | undefined
let requestSequence = 0

watch([page, pageSize], () => {
  if (visible.value) void loadDocuments()
})

watch(visible, (opened) => {
  if (!opened && searchTimer) {
    clearTimeout(searchTimer)
    searchTimer = undefined
  }
})

async function loadDocuments() {
  const sequence = ++requestSequence
  loading.value = true
  try {
    const result = await listMyDocuments(
      page.value,
      pageSize.value,
      appliedKeyword.value,
    )
    if (sequence !== requestSequence) return
    if (result.total > 0 && page.value > Math.max(1, result.totalPages)) {
      page.value = Math.max(1, result.totalPages)
      return
    }
    items.value = result.items || []
    total.value = result.total || 0
  } catch {
    if (sequence === requestSequence) {
      items.value = []
      total.value = 0
    }
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

function onOpen() {
  selected.value = []
  keyword.value = ''
  appliedKeyword.value = ''
  page.value = 1
  pageSize.value = 10
  void loadDocuments()
}

function onSearchInput() {
  if (searchTimer) clearTimeout(searchTimer)
  searchTimer = setTimeout(() => {
    const pageChanged = page.value !== 1
    page.value = 1
    appliedKeyword.value = keyword.value.trim()
    if (!pageChanged) void loadDocuments()
  }, 280)
}

function onSearchClear() {
  if (searchTimer) clearTimeout(searchTimer)
  keyword.value = ''
  const pageChanged = page.value !== 1
  page.value = 1
  appliedKeyword.value = ''
  if (!pageChanged) void loadDocuments()
}

function isSelected(id: string) {
  return selected.value.some((item) => item.id === id)
}

function isExcluded(doc: MyDocument) {
  return props.excludedKeys.includes(`${doc.name}|${doc.sizeBytes}`)
}

function isDisabled(doc: MyDocument) {
  if (isExcluded(doc)) return true
  return !isSelected(doc.id) && selected.value.length >= props.maxSelectable
}

function toggleSelection(doc: MyDocument) {
  if (isDisabled(doc)) return
  const index = selected.value.findIndex((item) => item.id === doc.id)
  if (index >= 0) {
    selected.value.splice(index, 1)
    return
  }
  if (selected.value.length >= props.maxSelectable) return
  selected.value.push(doc)
}

function confirmSelection() {
  if (!selected.value.length) return
  const picked = [...selected.value]
  visible.value = false
  emit('confirm', picked)
}

function formatBytes(value: number) {
  const bytes = Number(value) || 0
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

function formatDate(value: string) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '-'
  return new Intl.DateTimeFormat('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(date)
}

function fileLabel(name: string) {
  const dot = name.lastIndexOf('.')
  return dot >= 0 ? name.slice(dot + 1).slice(0, 4).toUpperCase() : 'FILE'
}

function sourceLabel(doc: MyDocument) {
  const source = doc.source || (doc.sourceArtifactId ? 'AGENT' : 'LOCAL_UPLOAD')
  return source === 'AGENT' ? '智能体' : '本地上传'
}

onBeforeUnmount(() => {
  if (searchTimer) clearTimeout(searchTimer)
})
</script>

<style scoped>
.picker-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding-bottom: 14px;
  border-bottom: 1px solid var(--line-soft);
}

.picker-heading {
  display: flex;
  align-items: baseline;
  gap: 8px;
  color: var(--text-2);
  font-size: 12px;
}

.picker-heading strong {
  color: var(--text-1);
  font-size: 14px;
  font-weight: 650;
}

.picker-search {
  width: min(270px, 60%);
}

.picker-list {
  display: flex;
  max-height: min(390px, 48vh);
  flex-direction: column;
  gap: 5px;
  margin-top: 12px;
  overflow-y: auto;
  transition: opacity 0.15s ease;
}

.picker-list.loading {
  opacity: 0.55;
  pointer-events: none;
}

.picker-row {
  display: flex;
  align-items: center;
  gap: 11px;
  min-height: 58px;
  padding: 7px 10px;
  border: 1px solid transparent;
  border-radius: 10px;
  outline: none;
  background: transparent;
  cursor: pointer;
  transition:
    background-color 0.15s ease,
    border-color 0.15s ease;
}

.picker-row:hover,
.picker-row:focus-visible {
  background: var(--bg-card-muted);
}

.picker-row.selected {
  border-color: rgba(15, 118, 110, 0.24);
  background: var(--brand-tint);
}

.picker-row.disabled {
  cursor: default;
  opacity: 0.62;
}

.picker-file-badge {
  display: inline-flex;
  flex: 0 0 34px;
  align-items: center;
  justify-content: center;
  height: 34px;
  border-radius: 8px;
  background: #e7f8ef;
  color: #15803d;
  font-size: 8px;
  font-weight: 750;
  letter-spacing: 0.02em;
}

.picker-row-info {
  display: flex;
  flex: 1;
  min-width: 0;
  flex-direction: column;
  gap: 3px;
}

.picker-row-name {
  overflow: hidden;
  color: var(--text-1);
  font-size: 13px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.picker-row-meta {
  color: var(--text-3);
  font-size: 11px;
}

.picker-tag {
  flex: none;
  padding: 3px 7px;
  border-radius: 999px;
  background: var(--bg-hover);
  color: var(--text-3);
  font-size: 10.5px;
}

.picker-tag.selected {
  background: var(--brand-pill);
  color: var(--brand);
}

.picker-empty {
  display: flex;
  min-height: 240px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: var(--text-3);
  font-size: 12px;
  text-align: center;
}

.picker-empty .el-icon {
  font-size: 32px;
  opacity: 0.55;
}

.picker-empty strong {
  color: var(--text-2);
  font-size: 13px;
}

.picker-spin {
  animation: picker-spin 1s linear infinite;
}

.picker-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.picker-selection-count {
  color: var(--text-3);
  font-size: 12px;
}

.picker-footer-actions {
  display: flex;
  gap: 8px;
}

@keyframes picker-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 640px) {
  .picker-toolbar {
    align-items: stretch;
    flex-direction: column;
  }

  .picker-search {
    width: 100%;
  }

  .picker-footer {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
