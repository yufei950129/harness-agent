<template>
  <div class="auth-stage">
    <OceanFishBackground />

    <div class="auth-card">
      <div class="auth-brand">
        <div class="auth-logo">
          <svg width="17" height="17" viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="M13 2L4.5 13.5H11L9.5 22 19 10h-6.5L13 2z" fill="#fff" />
          </svg>
        </div>
        <div class="auth-brandname">Harness Agent</div>
      </div>

      <h1 class="auth-title">登录</h1>
      <p class="auth-sub">欢迎回来，登录你的肥鱼智能体工作台</p>

      <el-form ref="formRef" :model="form" :rules="rules" label-position="top" @submit.prevent="submit">
        <el-form-item label="用户名" prop="username">
          <el-input
            v-model="form.username"
            placeholder="请输入用户名"
            autocomplete="username"
            @input="errorMsg = ''"
          />
        </el-form-item>

        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            show-password
            placeholder="请输入密码"
            autocomplete="current-password"
            @input="errorMsg = ''"
            @keyup.enter="submit"
          />
        </el-form-item>

        <el-form-item label="验证码" prop="captchaCode">
          <div class="captcha-row">
            <el-input
              v-model="form.captchaCode"
              maxlength="4"
              placeholder="请输入右侧验证码"
              autocomplete="off"
              @input="normalizeCaptchaCode"
              @keyup.enter="submit"
            />
            <button
              type="button"
              class="captcha-image"
              :class="{ loading: captchaLoading }"
              :disabled="captchaLoading"
              title="点击刷新验证码"
              aria-label="刷新验证码"
              @click="loadCaptcha"
            >
              <img v-if="captchaImage" :src="captchaImage" alt="登录验证码" />
              <span v-else>{{ captchaLoading ? '加载中…' : '点击重试' }}</span>
            </button>
          </div>
        </el-form-item>

        <div v-if="errorMsg" class="auth-error">
          <el-icon><WarningFilled /></el-icon>
          <span>{{ errorMsg }}</span>
        </div>

        <div class="auth-aux">
          <el-checkbox v-model="form.remember">记住我</el-checkbox>
          <span class="auth-link" @click="forgot">忘记密码？</span>
        </div>

        <el-button type="primary" class="auth-submit" :loading="loading" @click="submit">
          {{ loading ? '登录中…' : '登 录' }}
        </el-button>
      </el-form>

      <div class="auth-version">Harness Agent · v2.4.0</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { WarningFilled } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { getCaptcha } from '@/api/auth'
import { extractErrorMessage } from '@/api/request'
import OceanFishBackground from '@/components/OceanFishBackground.vue'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()

const formRef = ref<FormInstance>()
const loading = ref(false)
const errorMsg = ref('')
const captchaId = ref('')
const captchaImage = ref('')
const captchaLoading = ref(false)
const form = reactive({
  username: '',
  password: '',
  captchaCode: '',
  remember: true,
})

const rules: FormRules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 2, message: '用户名至少 2 个字符', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, message: '密码至少 6 位', trigger: 'blur' },
  ],
  captchaCode: [
    { required: true, message: '请输入验证码', trigger: 'blur' },
    { pattern: /^[A-Z0-9]{4}$/, message: '请输入 4 位验证码', trigger: 'blur' },
  ],
}

function normalizeCaptchaCode() {
  form.captchaCode = form.captchaCode.toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 4)
  errorMsg.value = ''
}

async function loadCaptcha() {
  if (captchaLoading.value) return
  captchaLoading.value = true
  try {
    const result = await getCaptcha()
    captchaId.value = result.captchaId
    captchaImage.value = result.image
    form.captchaCode = ''
  } catch (error) {
    captchaId.value = ''
    captchaImage.value = ''
    errorMsg.value = extractErrorMessage(error)
  } finally {
    captchaLoading.value = false
  }
}

async function submit() {
  if (loading.value) return
  errorMsg.value = ''
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  if (!captchaId.value) {
    await loadCaptcha()
    if (captchaId.value) errorMsg.value = '验证码已刷新，请重新输入'
    return
  }
  loading.value = true
  try {
    await auth.login(form.username, form.password, captchaId.value, form.captchaCode)
    ElMessage.success('登录成功')
    router.push((route.query.redirect as string) || '/')
  } catch (error) {
    errorMsg.value = extractErrorMessage(error)
    await loadCaptcha()
  } finally {
    loading.value = false
  }
}

function forgot() {
  ElMessage.info('请联系管理员重置密码')
}

onMounted(loadCaptcha)
</script>

<style scoped>
.auth-stage {
  justify-content: flex-end;
  padding: 48px clamp(32px, 7vw, 112px);
  background: #020d17;
}

.auth-card {
  width: 410px;
  border: 1px solid rgba(255, 255, 255, 0.56);
  background: rgba(249, 253, 255, 0.9);
  box-shadow:
    0 34px 90px rgba(0, 8, 18, 0.4),
    0 2px 8px rgba(0, 20, 35, 0.12),
    inset 0 1px 0 rgba(255, 255, 255, 0.9);
  backdrop-filter: blur(22px) saturate(1.08);
}

.auth-logo {
  background: linear-gradient(145deg, #17b8a6, #087a72);
  box-shadow: 0 5px 16px rgba(14, 116, 105, 0.24);
}

.auth-sub {
  margin-bottom: 26px;
}

.captcha-row {
  display: flex;
  width: 100%;
  align-items: stretch;
  gap: 10px;
}

.captcha-row :deep(.el-input) {
  min-width: 0;
  flex: 1;
}

.captcha-image {
  display: grid;
  width: 132px;
  height: 44px;
  flex: none;
  place-items: center;
  overflow: hidden;
  padding: 0;
  border: 1px solid rgba(121, 146, 158, 0.24);
  border-radius: 8px;
  background: #f7fcfb;
  color: #6b7f83;
  font: inherit;
  font-size: 12px;
  cursor: pointer;
  transition:
    border-color 150ms ease,
    opacity 150ms ease;
}

.captcha-image:hover:not(:disabled) {
  border-color: #14b8a6;
}

.captcha-image.loading {
  opacity: 0.65;
  cursor: wait;
}

.captcha-image img {
  display: block;
  width: 100%;
  height: 100%;
  object-fit: fill;
}

.auth-stage :deep(.el-input__wrapper) {
  background: rgba(255, 255, 255, 0.74);
  box-shadow: 0 0 0 1px rgba(121, 146, 158, 0.22) inset;
}

.auth-stage :deep(.el-input__wrapper.is-focus) {
  background: rgba(255, 255, 255, 0.94);
}

@media (max-width: 820px) {
  .auth-stage {
    justify-content: center;
    align-items: flex-end;
    padding: 190px 18px 24px;
    background: rgba(2, 13, 23, 0.2);
  }

  .auth-card {
    width: min(410px, 100%);
    background: rgba(249, 253, 255, 0.9);
  }
}
</style>
