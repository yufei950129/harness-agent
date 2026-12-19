<template>
  <div class="hg-view model-config-view">
    <header class="page-head">
      <div>
        <h1>模型配置</h1>
        <p>统一管理全系统的模型接口兼容方、模型名称、服务地址和 API Key</p>
      </div>
      <span class="config-user">当前用户：{{ auth.username }}</span>
    </header>

    <section v-loading="loading" class="model-card">
      <div class="model-card-head">
        <div>
          <h2>全局统一模型</h2>
          <p>所有普通对话、自定义智能体、Durable 任务和定时任务都实时使用这里的配置。</p>
        </div>
        <span class="config-state" :class="{ saved: !dirty && !loading }">
          {{ saving ? '保存中…' : dirty ? '有未保存修改' : '已同步全局' }}
        </span>
      </div>

      <el-form class="model-form" label-position="top" :disabled="!canEdit">
        <div class="form-grid">
          <el-form-item label="模型接口兼容方" required>
            <el-select
              v-model="form.provider"
              style="width: 100%"
              placeholder="选择模型接口兼容方"
              @change="onProviderChange"
            >
              <el-option
                v-for="option in options"
                :key="option.provider"
                :label="option.label"
                :value="option.provider"
              />
            </el-select>
          </el-form-item>

          <el-form-item label="模型名称" required>
            <el-input
              v-model="form.modelName"
              maxlength="128"
              :placeholder="modelNamePlaceholder"
              autocomplete="off"
            />
          </el-form-item>
        </div>

        <el-form-item label="模型服务地址" required>
          <el-input
            v-model="form.baseUrl"
            maxlength="512"
            placeholder="请输入模型接口地址"
            autocomplete="off"
          />
          <div v-if="baseUrlHint" class="field-hint">
            {{ baseUrlHint }}
          </div>
        </el-form-item>

        <el-form-item label="模型 API Key">
          <el-input
            v-model="form.apiKey"
            type="password"
            show-password
            maxlength="1024"
            autocomplete="new-password"
            :disabled="currentOption && !currentOption.needsApiKey"
            :placeholder="apiKeyPlaceholder"
          />
          <div class="field-hint">
            {{ apiKeyHint }}
          </div>
        </el-form-item>

        <el-form-item label="上下文压缩模型（可选）">
          <el-input
            v-model="form.compactionModel"
            maxlength="128"
            placeholder="留空时沿用主模型"
            autocomplete="off"
          />
          <div class="field-hint">
            用于长对话上下文压缩，沿用上面的模型接口兼容方和 API Key，仅可指定不同模型名称。
          </div>
        </el-form-item>
      </el-form>

      <div class="model-note">
        <span class="note-dot" aria-hidden="true"></span>
        <span>保存后缓存会立即失效，下一次对话和任务执行自动使用新配置。</span>
      </div>

      <footer class="model-actions">
        <span v-if="settings?.updatedAt" class="updated-at">
          最近更新：{{ settings.updatedBy || 'system' }} · {{ formatTime(settings.updatedAt) }}
        </span>
        <span class="spacer" />
        <el-button :disabled="!dirty || saving" @click="resetForm">重置</el-button>
        <el-button
          v-if="canEdit"
          type="primary"
          :loading="saving"
          :disabled="!dirty"
          @click="save"
        >
          保存配置
        </el-button>
      </footer>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  getModelOptions,
  getModelSettings,
  updateModelSettings,
  type ModelProviderOption,
  type ModelSettings,
} from '@/api/model'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const saving = ref(false)
const options = ref<ModelProviderOption[]>([])
const settings = ref<ModelSettings | null>(null)
const form = reactive({
  provider: 'openai',
  modelName: '',
  baseUrl: '',
  compactionModel: '',
  apiKey: '',
})

const canEdit = computed(() => auth.hasPermi('system:model:edit'))
const currentOption = computed(() => options.value.find((item) => item.provider === form.provider))
const modelNamePlaceholder = computed(() => {
  const sample = currentOption.value?.models?.[0]
  return sample ? `例如 ${sample}` : '输入模型名称'
})
const baseUrlHint = computed(() => {
  if (form.provider === 'openai') {
    return 'OpenAI Chat Completions 兼容接口地址。'
  }
  if (form.provider === 'anthropic') {
    return 'Anthropic Messages 兼容接口地址。'
  }
  if (form.provider === 'ollama') {
    return 'Ollama 服务接口地址。'
  }
  return ''
})
const LEGACY_PROVIDER_MAP: Record<string, string> = {
  deepseek: 'openai',
  qwen: 'openai',
}
function normalizeProvider(provider: string) {
  if (options.value.some((item) => item.provider === provider)) return provider
  return LEGACY_PROVIDER_MAP[provider] || 'openai'
}
const dirty = computed(() => {
  const saved = settings.value
  if (!saved) return false
  return (
    form.provider !== normalizeProvider(saved.provider) ||
    form.modelName.trim() !== saved.modelName ||
    form.baseUrl.trim() !== saved.baseUrl ||
    form.compactionModel.trim() !== (saved.compactionModel || '') ||
    form.apiKey.trim() !== (saved.apiKey || '')
  )
})
const apiKeyPlaceholder = computed(() => {
  if (currentOption.value && !currentOption.value.needsApiKey) return '该提供方无需 API Key'
  return settings.value?.apiKeyConfigured
    ? '当前 API Key 已加载，可直接查看和修改'
    : '请输入模型 API Key'
})
const apiKeyHint = computed(() => {
  if (currentOption.value && !currentOption.value.needsApiKey) {
    return 'Ollama 使用本地服务，不需要访问密钥。'
  }
  return settings.value?.apiKeyConfigured
    ? '当前已保存的 API Key 会直接显示在这里，保存时按输入内容更新。'
    : '当前尚未配置 API Key。'
})

function fillForm(value: ModelSettings) {
  form.provider = normalizeProvider(value.provider)
  form.modelName = value.modelName
  form.baseUrl = value.baseUrl
  form.compactionModel = value.compactionModel || ''
  form.apiKey = value.apiKey || ''
}

function resetForm() {
  if (settings.value) fillForm(settings.value)
}

function onProviderChange(provider: string) {
  const option = options.value.find((item) => item.provider === provider)
  if (!option) return
  form.baseUrl = ''
  form.apiKey = ''
}

async function load() {
  loading.value = true
  try {
    const [providerOptions, current] = await Promise.all([getModelOptions(), getModelSettings()])
    options.value = providerOptions
    settings.value = current
    fillForm(current)
  } finally {
    loading.value = false
  }
}

async function save() {
  if (!form.provider || !form.modelName.trim() || !form.baseUrl.trim()) {
    ElMessage.warning('请完整填写模型接口兼容方、模型名称和服务地址')
    return
  }
  const option = currentOption.value
  if ((!option || option.needsApiKey) && !form.apiKey.trim()) {
    ElMessage.warning('请填写模型 API Key')
    return
  }
  saving.value = true
  try {
    const result = await updateModelSettings({
      provider: form.provider,
      modelName: form.modelName.trim(),
      baseUrl: form.baseUrl.trim(),
      compactionModel: form.compactionModel.trim(),
      apiKey: form.apiKey.trim(),
    })
    settings.value = result
    fillForm(result)
    ElMessage.success('模型配置已保存并应用到所有对话')
  } finally {
    saving.value = false
  }
}

function formatTime(value: string) {
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN')
}

onMounted(load)
</script>

<style scoped>
.model-config-view {
  min-height: 100%;
}

.config-user {
  color: var(--text-3);
  font-size: 12px;
}

.model-card {
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--bg-card);
  box-shadow: var(--hg-shadow);
}

.model-card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  padding: 20px 22px 16px;
  border-bottom: 1px solid var(--line-soft);
}

.model-card-head h2 {
  margin: 0;
  color: var(--text-1);
  font-size: 16px;
  font-weight: 600;
}

.model-card-head p {
  margin: 5px 0 0;
  color: var(--text-3);
  font-size: 12px;
  line-height: 1.6;
}

.config-state {
  flex: none;
  padding: 3px 9px;
  border-radius: 100px;
  background: #fff7e8;
  color: #b26a00;
  font-size: 11px;
}

.config-state.saved {
  background: var(--brand-tint);
  color: var(--brand);
}

.model-form {
  padding: 20px 22px 6px;
}

.form-grid {
  display: grid;
  grid-template-columns: minmax(220px, 0.8fr) minmax(260px, 1.2fr);
  gap: 16px;
}

.model-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.model-form :deep(.el-form-item__label) {
  color: var(--text-2);
  font-size: 12px;
  font-weight: 600;
}

.field-hint {
  width: 100%;
  margin-top: 6px;
  color: var(--text-3);
  font-size: 11px;
  line-height: 1.5;
}

.model-note {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 2px 22px 18px;
  padding: 10px 12px;
  border-radius: 9px;
  background: var(--brand-tint);
  color: var(--text-2);
  font-size: 12px;
}

.note-dot {
  width: 6px;
  height: 6px;
  flex: none;
  border-radius: 50%;
  background: var(--brand);
}

.model-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 22px 18px;
  border-top: 1px solid var(--line-soft);
}

.updated-at {
  color: var(--text-3);
  font-size: 11px;
}

.spacer {
  flex: 1;
}

@media (max-width: 760px) {
  .form-grid {
    grid-template-columns: 1fr;
    gap: 0;
  }

  .model-card-head,
  .model-actions {
    flex-wrap: wrap;
  }
}
</style>
