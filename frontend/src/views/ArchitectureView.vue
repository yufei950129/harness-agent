<template>
  <div class="architecture-view" :class="{ 'is-unlocked': unlocked }">
    <template v-if="!unlocked">
      <div class="architecture-auth-card">
        <div class="architecture-auth-badge">ARCH</div>
        <h1>HarnessAgent 系统架构图</h1>
        <p>完整架构图仅对持有授权码的用户开放，请向管理员获取授权码。</p>
        <el-input
          v-model="code"
          size="large"
          maxlength="64"
          clearable
          placeholder="请输入架构图授权码"
          @keyup.enter="verify"
        />
        <el-button
          class="architecture-verify-btn"
          type="primary"
          size="large"
          :loading="verifying"
          :disabled="!code.trim()"
          @click="verify"
        >
          验证并查看架构图
        </el-button>
        <div v-if="errorMessage" class="architecture-error">{{ errorMessage }}</div>
        <div class="architecture-auth-footer">
          <a href="/">返回 HarnessAgent</a>
        </div>
      </div>
    </template>

    <template v-else>
      <div class="architecture-toolbar">
        <span class="architecture-verified">✓ 已验证授权</span>
        <div class="architecture-toolbar-actions">
          <el-button size="small" @click="printDiagram">打印 / 保存 PDF</el-button>
          <el-button size="small" @click="lockDiagram">退出查看</el-button>
        </div>
      </div>
      <iframe
        ref="diagramFrame"
        class="architecture-frame"
        :srcdoc="diagramHtml"
        title="HarnessAgent 系统架构图"
        sandbox="allow-scripts allow-same-origin allow-modals allow-top-navigation-by-user-activation"
      />
    </template>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { verifyArchitectureAccessCode } from '@/api/accessCode'
import { extractErrorMessage } from '@/api/request'

const code = ref('')
const verifying = ref(false)
const unlocked = ref(false)
const diagramHtml = ref('')
const errorMessage = ref('')
const diagramFrame = ref<HTMLIFrameElement>()

async function verify() {
  const input = code.value.trim()
  if (!input || verifying.value) return
  verifying.value = true
  errorMessage.value = ''
  try {
    const result = await verifyArchitectureAccessCode(input)
    if (result.valid && result.html) {
      diagramHtml.value = result.html
      unlocked.value = true
    } else {
      errorMessage.value = result.message || '授权码无效或已停用'
    }
  } catch (error) {
    errorMessage.value = extractErrorMessage(error)
  } finally {
    verifying.value = false
  }
}

function printDiagram() {
  diagramFrame.value?.contentWindow?.print()
}

function lockDiagram() {
  unlocked.value = false
  diagramHtml.value = ''
  code.value = ''
  errorMessage.value = ''
}
</script>

<style scoped>
.architecture-view {
  display: flex;
  min-height: 100vh;
  margin: -20px;
  padding: 20px;
  background: #f2f6fb;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
}

.architecture-view.is-unlocked {
  display: flex;
  padding: 0;
  flex-direction: column;
  align-items: stretch;
  justify-content: flex-start;
  background: #f2f6fb;
}

.architecture-auth-card {
  width: min(520px, calc(100vw - 40px));
  padding: 34px 36px 28px;
  border: 1px solid #d7e2ee;
  border-radius: 18px;
  background: #fff;
  box-shadow: 0 18px 48px rgba(27, 54, 93, 0.12);
  text-align: center;
}

.architecture-auth-badge {
  display: inline-grid;
  width: 52px;
  height: 52px;
  margin-bottom: 14px;
  place-items: center;
  border-radius: 15px;
  background: linear-gradient(135deg, #0f766e, #1f6feb);
  color: #fff;
  font-size: 15px;
  font-weight: 800;
  letter-spacing: 0.08em;
}

.architecture-auth-card h1 {
  margin: 0;
  color: #102a43;
  font-size: 24px;
}

.architecture-auth-card p {
  margin: 10px 0 22px;
  color: #627d98;
  font-size: 13px;
  line-height: 1.7;
}

.architecture-verify-btn {
  width: 100%;
  margin-top: 14px;
}

.architecture-error {
  margin-top: 12px;
  color: #dc2626;
  font-size: 13px;
}

.architecture-auth-footer {
  margin-top: 20px;
  font-size: 13px;
}

.architecture-auth-footer a {
  color: var(--brand);
  font-weight: 600;
  text-decoration: none;
}

.architecture-toolbar {
  display: flex;
  height: 46px;
  flex: none;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 0 18px;
  border-bottom: 1px solid #d7e2ee;
  background: #fff;
}

.architecture-verified {
  color: #0f766e;
  font-size: 13px;
  font-weight: 700;
}

.architecture-toolbar-actions {
  display: flex;
  gap: 8px;
}

.architecture-frame {
  display: block;
  width: 100%;
  min-height: calc(100vh - 46px);
  flex: 1;
  border: 0;
  background: #f2f6fb;
}
</style>
