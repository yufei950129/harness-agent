<template>
  <el-dialog
    v-model="visible"
    :title="document ? `修改文档 · ${document.name}` : '修改文档'"
    width="min(1280px, 94vw)"
    top="3vh"
    append-to-body
    destroy-on-close
    class="knowledge-edit-dialog"
    @closed="onClosed"
  >
    <div v-if="errorMessage" class="edit-error">
      <el-icon><Document /></el-icon>
      <strong>{{ errorMessage }}</strong>
      <span>仅 Word、Excel、PowerPoint、OpenDocument、RTF 等可编辑文档支持修改。</span>
    </div>
    <div v-else class="editor-shell">
      <div class="editor-bar">
        <span class="editor-dot" :class="{ active: !loading && frameName }"></span>
        <strong>LibreOffice 在线修改</strong>
        <span>修改内容会自动保存，并更新知识库索引</span>
      </div>
      <div class="editor-body">
        <iframe
          v-if="frameName"
          :name="frameName"
          class="editor-frame"
          :title="`${document?.name || '文档'} - LibreOffice 在线编辑`"
          allow="clipboard-read; clipboard-write; fullscreen"
          allowfullscreen
          @load="onFrameLoad"
        />
        <div v-if="loading" class="editor-loading">
          <span class="editor-spinner"></span>
          <strong>正在启动 LibreOffice 在线修改…</strong>
          <span>首次加载需要启动文档服务，请稍候</span>
        </div>
      </div>
    </div>
    <template #footer>
      <div class="edit-footer">
        <span>关闭后稍等片刻，原知识库片段会被修改后的正文替换。</span>
        <el-button type="primary" @click="visible = false">关闭</el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { Document } from '@element-plus/icons-vue'
import { extractErrorMessage } from '@/api/request'
import {
  getCollaboraConfig,
  openKnowledgeDocumentCollaboraSession,
  type CollaboraLaunch,
} from '@/api/collabora'
import type { KnowledgeDocument } from '@/api/knowledgeBase'

const props = defineProps<{
  modelValue: boolean
  document: KnowledgeDocument | null
}>()
const emit = defineEmits<{
  (event: 'update:modelValue', value: boolean): void
  (event: 'closed'): void
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (value: boolean) => emit('update:modelValue', value),
})
const loading = ref(false)
const frameName = ref('')
const formSubmitted = ref(false)
const errorMessage = ref('')
let sequence = 0
let frameSequence = 0

watch(
  () => props.modelValue,
  (opened) => {
    if (opened) void startEditing()
  },
)

async function startEditing() {
  const current = props.document
  if (!current) return
  const requestId = ++sequence
  loading.value = true
  frameName.value = ''
  formSubmitted.value = false
  errorMessage.value = ''
  try {
    const config = await getCollaboraConfig()
    const ext = extensionOf(current.name)
    if (!config.enabled) throw new Error('在线 Office 编辑未启用')
    if (!(config.editableExtensions || []).includes(ext)) {
      throw new Error('该文档格式不支持 Office 在线修改')
    }
    if (current.sizeBytes > (config.maxFileBytes || 50 * 1024 * 1024)) {
      throw new Error('文档超过在线编辑大小限制')
    }
    const launch = await openKnowledgeDocumentCollaboraSession(
      current.knowledgeBaseId,
      current.id,
    )
    if (requestId !== sequence) return
    frameName.value = `knowledge-editor-${++frameSequence}`
    await nextTick()
    if (requestId !== sequence) return
    submitLaunch(launch)
  } catch (error) {
    if (requestId !== sequence) return
    errorMessage.value = extractErrorMessage(error)
    loading.value = false
  }
}

function submitLaunch(launch: CollaboraLaunch) {
  if (!frameName.value) return
  const form = document.createElement('form')
  form.method = 'POST'
  const action = new URL(launch.actionUrl, window.location.origin)
  action.searchParams.set('WOPISrc', launch.wopiSrc)
  form.action = action.toString()
  form.target = frameName.value
  form.style.display = 'none'
  const fields: Record<string, string> = {
    access_token: launch.accessToken,
    access_token_ttl: String(launch.accessTokenTtl),
    WOPISrc: launch.wopiSrc,
    ui: launch.ui || '{}',
  }
  for (const [name, value] of Object.entries(fields)) {
    const input = document.createElement('input')
    input.type = 'hidden'
    input.name = name
    input.value = value
    form.appendChild(input)
  }
  document.body.appendChild(form)
  formSubmitted.value = true
  form.submit()
  form.remove()
}

function onFrameLoad() {
  if (formSubmitted.value) {
    formSubmitted.value = false
    loading.value = false
  }
}

function onClosed() {
  sequence += 1
  loading.value = false
  frameName.value = ''
  formSubmitted.value = false
  errorMessage.value = ''
  emit('closed')
}

function extensionOf(name: string) {
  const dot = name.lastIndexOf('.')
  return dot >= 0 ? name.slice(dot + 1).toLowerCase() : ''
}
</script>

<style scoped>
.editor-shell {
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: #fff;
}

.editor-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 42px;
  padding: 0 14px;
  border-bottom: 1px solid var(--line-soft);
  color: var(--text-2);
  font-size: 12px;
}

.editor-bar strong {
  color: var(--text-1);
  font-size: 13px;
}

.editor-bar span:last-child {
  margin-left: auto;
  color: var(--text-3);
  font-size: 11.5px;
}

.editor-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #9ca3af;
}

.editor-dot.active {
  background: #22c55e;
  box-shadow: 0 0 0 3px rgba(34, 197, 94, 0.14);
}

.editor-body {
  position: relative;
  height: min(72vh, 760px);
  min-height: 520px;
  background: #eef0f3;
}

.editor-frame {
  display: block;
  width: 100%;
  height: 100%;
  border: 0;
  background: #fff;
}

.editor-loading,
.edit-error {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 9px;
  color: var(--text-2);
  font-size: 12.5px;
  text-align: center;
}

.editor-loading {
  position: absolute;
  inset: 0;
  background: rgba(248, 250, 252, 0.94);
}

.editor-loading span:last-child,
.edit-error span {
  color: var(--text-3);
}

.editor-spinner {
  width: 24px;
  height: 24px;
  border: 2px solid rgba(15, 118, 110, 0.18);
  border-top-color: var(--brand);
  border-radius: 50%;
  animation: edit-spin 0.8s linear infinite;
}

.edit-error {
  min-height: 420px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--bg-card-muted);
}

.edit-error .el-icon {
  font-size: 36px;
  opacity: 0.5;
}

.edit-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  color: var(--text-3);
  font-size: 12px;
}

@keyframes edit-spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
