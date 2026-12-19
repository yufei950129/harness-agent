<template>
  <div class="hg-view prompt-settings">
    <header class="page-head">
      <div>
        <h1>系统提示词</h1>
        <p>配置智能体的角色、行为规范和默认工作方式</p>
      </div>
      <span class="prompt-user">当前用户：{{ auth.username }}</span>
    </header>

    <section v-loading="loading" class="prompt-card">
      <div class="prompt-card-head">
        <div>
          <h2>会话系统提示</h2>
          <p>保存后，新建会话会使用新的提示词；已冻结的历史会话保持不变。</p>
        </div>
        <span class="prompt-state" :class="{ saved: !dirty && saved }">
          {{ saving ? '保存中…' : dirty ? '有未保存修改' : '已保存' }}
        </span>
      </div>

      <el-input
        v-model="prompt"
        type="textarea"
        :disabled="!auth.hasPermi('prompt:edit')"
        :rows="18"
        resize="vertical"
        maxlength="100000"
        show-word-limit
        placeholder="输入系统提示词"
        class="prompt-editor"
      />

      <div class="prompt-actions">
        <el-button
          v-if="auth.hasPermi('prompt:edit')"
          :disabled="saving"
          @click="restoreDefault"
        >
          恢复默认提示词
        </el-button>
        <span class="prompt-spacer" />
        <el-button
          v-if="auth.hasPermi('prompt:edit')"
          type="primary"
          :loading="saving"
          :disabled="!dirty"
          @click="save"
        >
          保存配置
        </el-button>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getSystemPrompt, updateSystemPrompt } from '@/api/systemPrompt'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const prompt = ref('')
const savedPrompt = ref('')
const defaultPrompt = ref('')
const loading = ref(false)
const saving = ref(false)

const dirty = computed(() => prompt.value !== savedPrompt.value)
const saved = computed(() => !!savedPrompt.value)

onMounted(async () => {
  loading.value = true
  try {
    const config = await getSystemPrompt()
    prompt.value = config.prompt
    savedPrompt.value = config.prompt
    defaultPrompt.value = config.defaultPrompt
  } finally {
    loading.value = false
  }
})

function restoreDefault() {
  prompt.value = defaultPrompt.value
}

async function save() {
  const value = prompt.value.trim()
  if (!value) {
    ElMessage.warning('系统提示词不能为空')
    return
  }
  saving.value = true
  try {
    const result = await updateSystemPrompt(value)
    prompt.value = result.prompt
    savedPrompt.value = result.prompt
    ElMessage.success('系统提示词已保存，将用于新会话')
  } finally {
    saving.value = false
  }
}
</script>

<style scoped>
.prompt-settings {
  min-height: 100%;
}

.prompt-user {
  color: var(--text-3);
  font-size: 12px;
}

.prompt-card {
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--bg-card);
  box-shadow: var(--hg-shadow);
}

.prompt-card-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  padding: 20px 22px 16px;
  border-bottom: 1px solid var(--line-soft);
}

.prompt-card-head h2 {
  margin: 0;
  color: var(--text-1);
  font-size: 16px;
  font-weight: 600;
}

.prompt-card-head p {
  margin: 5px 0 0;
  color: var(--text-3);
  font-size: 12px;
}

.prompt-state {
  flex: none;
  padding: 3px 9px;
  border-radius: 100px;
  background: #fff7e8;
  color: #b26a00;
  font-size: 11px;
}

.prompt-state.saved {
  background: var(--brand-tint);
  color: var(--brand);
}

.prompt-editor {
  display: block;
  padding: 18px 20px 12px;
}

.prompt-editor :deep(.el-textarea__inner) {
  min-height: 420px !important;
  padding: 14px 16px;
  border-radius: 10px;
  color: var(--text-1);
  font-family: var(--hg-mono);
  font-size: 13px;
  line-height: 1.7;
  box-shadow: 0 0 0 1px var(--line) inset;
}

.prompt-editor :deep(.el-textarea__inner:focus) {
  box-shadow: 0 0 0 1px var(--brand) inset;
}

.prompt-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 20px 18px;
}

.prompt-spacer {
  flex: 1;
}
</style>
