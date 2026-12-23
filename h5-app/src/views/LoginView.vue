<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { showToast } from 'vant'
import { getCaptcha } from '@/api/auth'
import { extractErrorMessage } from '@/api/request'
import { useAuthStore } from '@/stores/auth'
import MiniCompanionAvatar from '@/components/MiniCompanionAvatar.vue'
import { refreshMiniCompanion, useMiniCompanion } from '@/composables/miniCompanion'

const auth = useAuthStore()
const { activeCompanion } = useMiniCompanion()
const companionVariant = computed(() => activeCompanion.value?.variant || 'fatfish')
const companionName = computed(() => activeCompanion.value?.name || '肥鱼')
const router = useRouter()
const route = useRoute()

const loading = ref(false)
const captchaLoading = ref(false)
const showPassword = ref(false)
const captchaId = ref('')
const captchaImage = ref('')
const form = reactive({ username: '', password: '', captchaCode: '' })

function normalizeCaptcha() {
  form.captchaCode = form.captchaCode.toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 4)
}

async function loadCaptcha() {
  if (captchaLoading.value) return
  captchaLoading.value = true
  try {
    const captcha = await getCaptcha()
    captchaId.value = captcha.captchaId
    captchaImage.value = captcha.image
    form.captchaCode = ''
  } catch (error) {
    captchaId.value = ''
    captchaImage.value = ''
    showToast({ type: 'fail', message: extractErrorMessage(error) })
  } finally {
    captchaLoading.value = false
  }
}

async function submit() {
  if (loading.value) return
  const username = form.username.trim()
  if (username.length < 2) {
    showToast({ type: 'fail', message: '请输入正确的用户名' })
    return
  }
  if (form.password.length < 6) {
    showToast({ type: 'fail', message: '密码至少 6 位' })
    return
  }
  if (!/^[A-Z0-9]{4}$/.test(form.captchaCode)) {
    showToast({ type: 'fail', message: '请输入 4 位验证码' })
    return
  }
  if (!captchaId.value) {
    await loadCaptcha()
    showToast({ type: 'fail', message: '验证码已刷新，请重新输入' })
    return
  }
  loading.value = true
  try {
    await auth.login(username, form.password, captchaId.value, form.captchaCode)
    localStorage.removeItem('h5_last_session')
    showToast({ type: 'success', message: '登录成功' })
    let redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    const basePath = (import.meta.env.BASE_URL || '/h5/').replace(/\/$/, '')
    if (basePath && redirect.startsWith(basePath + '/')) redirect = redirect.slice(basePath.length)
    else if (basePath && redirect === basePath) redirect = '/'
    await router.replace(redirect.startsWith('/') ? redirect : '/')
  } catch (error) {
    showToast({ type: 'fail', message: extractErrorMessage(error) })
    await loadCaptcha()
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  refreshMiniCompanion()
  void loadCaptcha()
})
</script>

<template>
  <main class="login-page safe-top safe-bottom">
    <section class="brand-panel">
      <span class="fish-emblem">
        <MiniCompanionAvatar :variant="companionVariant" :label="companionName" />
      </span>
      <h1>肥鱼智能体</h1>
      <p class="brand-copy">打通业务系统，让每个流程在对话里完成。</p>
    </section>

    <section class="login-card">
      <div class="card-heading">
        <div>
          <h2>欢迎回来</h2>
          <p>登录后继续你的智能体会话</p>
        </div>
        <span class="secure-badge">
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path d="M7 11V8a5 5 0 0 1 10 0v3" />
            <rect x="5" y="11" width="14" height="9" rx="2.2" />
          </svg>
          安全登录
        </span>
      </div>

      <form class="login-form" @submit.prevent="submit">
        <label class="field">
          <span class="field-label">用户名</span>
          <span class="field-box">
            <svg viewBox="0 0 24 24" aria-hidden="true">
              <circle cx="12" cy="8" r="3.4" />
              <path d="M5.5 19c.8-3.2 3.2-5 6.5-5s5.7 1.8 6.5 5" />
            </svg>
            <input
              v-model="form.username"
              name="username"
              autocomplete="username"
              inputmode="text"
              placeholder="请输入用户名"
            />
          </span>
        </label>

        <label class="field">
          <span class="field-label">密码</span>
          <span class="field-box">
            <svg viewBox="0 0 24 24" aria-hidden="true">
              <rect x="5" y="10" width="14" height="10" rx="2.4" />
              <path d="M8.5 10V7.8a3.5 3.5 0 0 1 7 0V10" />
            </svg>
            <input
              v-model="form.password"
              name="password"
              :type="showPassword ? 'text' : 'password'"
              autocomplete="current-password"
              placeholder="请输入密码"
            />
            <button
              class="password-toggle"
              type="button"
              :aria-label="showPassword ? '隐藏密码' : '显示密码'"
              @click="showPassword = !showPassword"
            >
              <svg v-if="!showPassword" viewBox="0 0 24 24" aria-hidden="true">
                <path d="M2.8 12s3.3-6 9.2-6 9.2 6 9.2 6-3.3 6-9.2 6-9.2-6-9.2-6Z" />
                <circle cx="12" cy="12" r="2.7" />
              </svg>
              <svg v-else viewBox="0 0 24 24" aria-hidden="true">
                <path d="M3 3l18 18M9.8 6.4A9.8 9.8 0 0 1 12 6c5.9 0 9.2 6 9.2 6a14 14 0 0 1-2.4 3.1M6.1 7.5A15.4 15.4 0 0 0 2.8 12s3.3 6 9.2 6c1 0 1.9-.2 2.7-.4" />
                <path d="M10 10a2.8 2.8 0 0 0 4 4" />
              </svg>
            </button>
          </span>
        </label>

        <label class="field">
          <span class="field-label">验证码</span>
          <span class="captcha-row">
            <span class="field-box captcha-input">
              <svg viewBox="0 0 24 24" aria-hidden="true">
                <path d="M6 7h12v10H6z" />
                <path d="M9 4v3M15 4v3M9 17v3M15 17v3M4 10h2M4 14h2M18 10h2M18 14h2" />
              </svg>
              <input
                v-model="form.captchaCode"
                name="captcha"
                autocomplete="off"
                autocapitalize="characters"
                inputmode="text"
                maxlength="4"
                placeholder="4 位验证码"
                @input="normalizeCaptcha"
              />
            </span>
            <button
              class="captcha-image"
              type="button"
              :disabled="captchaLoading"
              aria-label="刷新验证码"
              @click="loadCaptcha"
            >
              <img v-if="captchaImage" :src="captchaImage" alt="登录验证码" />
              <span v-else>{{ captchaLoading ? '加载中' : '点击加载' }}</span>
            </button>
          </span>
        </label>

        <button class="primary-btn submit-btn" type="submit" :disabled="loading">
          <span v-if="loading" class="button-spinner" aria-hidden="true" />
          {{ loading ? '正在登录…' : '登录' }}
        </button>
      </form>
    </section>
  </main>
</template>

<style scoped>
.login-page {
  position: relative;
  display: flex;
  height: 100%;
  min-height: 100dvh;
  flex-direction: column;
  justify-content: space-between;
  overflow: hidden auto;
  padding-right: 18px;
  padding-left: 18px;
  background:
    radial-gradient(circle at 84% -10%, rgba(94, 234, 212, 0.22), transparent 46%),
    linear-gradient(175deg, #042925 0%, #075149 42%, #0b6b62 72%, #0e7a70 100%);
}

.brand-panel {
  position: relative;
  z-index: 1;
  padding: max(36px, calc(var(--h5-safe-top) + 20px)) 2px 22px;
  color: #fff;
}

.fish-emblem {
  display: block;
  width: 60px;
  height: 60px;
  margin-bottom: 14px;
}

h1 {
  margin: 0;
  font-size: 30px;
  font-weight: 600;
  letter-spacing: 0.01em;
  line-height: 1.2;
}

.brand-copy {
  max-width: 250px;
  margin: 9px 0 0;
  color: rgba(228, 250, 246, 0.8);
  font-size: 13px;
  line-height: 1.62;
}

.login-card {
  position: relative;
  z-index: 2;
  margin-top: auto;
  margin-bottom: max(18px, var(--h5-safe-bottom));
  padding: 20px 16px 16px;
  border: 1px solid rgba(255, 255, 255, 0.9);
  border-radius: 26px;
  background: #fdfefe;
  box-shadow: 0 22px 50px rgba(2, 26, 24, 0.34);
}

.card-heading {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 16px;
}

.card-heading h2 {
  margin: 0;
  color: var(--h5-text);
  font-size: 20px;
  font-weight: 600;
  line-height: 1.25;
}

.card-heading p {
  margin: 3px 0 0;
  color: var(--h5-text-3);
  font-size: 12px;
}

.secure-badge {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 4px 8px;
  border-radius: 999px;
  background: var(--h5-primary-soft);
  color: var(--h5-primary-strong);
  font-size: 11px;
  font-weight: 600;
  white-space: nowrap;
}

.secure-badge svg {
  width: 12px;
  height: 12px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.9;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.login-form {
  display: flex;
  flex-direction: column;
  gap: 11px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.field-label {
  padding-left: 2px;
  color: var(--h5-text-2);
  font-size: 12px;
  font-weight: 600;
}

.field-box {
  display: flex;
  height: 48px;
  align-items: center;
  gap: 8px;
  padding: 0 12px;
  border: 1px solid var(--h5-border);
  border-radius: 14px;
  background: var(--h5-surface-soft);
  transition: border-color 150ms ease, box-shadow 150ms ease, background-color 150ms ease;
}

.field-box:focus-within {
  border-color: var(--h5-primary);
  background: #fff;
  box-shadow: 0 0 0 3px rgba(15, 118, 110, 0.14);
}

.field-box svg {
  width: 18px;
  height: 18px;
  flex: none;
  fill: none;
  stroke: var(--h5-text-3);
  stroke-width: 1.7;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.field-box input {
  min-width: 0;
  height: 100%;
  flex: 1;
  border: 0;
  outline: 0;
  background: transparent;
  color: var(--h5-text);
  font-size: 16px;
}

.field-box input::placeholder {
  color: #8b9f9c;
}

.password-toggle {
  display: inline-flex;
  width: 44px;
  height: 44px;
  flex: none;
  align-items: center;
  justify-content: center;
  padding: 0;
  border: 0;
  border-radius: 12px;
  background: transparent;
  color: var(--h5-primary);
}

.password-toggle:active {
  background: var(--h5-primary-soft);
}

.password-toggle svg {
  width: 21px;
  height: 21px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.7;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.captcha-row {
  display: flex;
  gap: 8px;
}

.captcha-input {
  min-width: 0;
  flex: 1;
}

.captcha-image {
  display: grid;
  width: 132px;
  height: 48px;
  flex: none;
  place-items: center;
  overflow: hidden;
  padding: 0;
  border: 1px solid var(--h5-border);
  border-radius: 14px;
  background: #f7fcfb;
  color: var(--h5-text-3);
  font-size: 11px;
}

.captcha-image img {
  display: block;
  width: 100%;
  height: 100%;
  padding: 1px 3px;
  object-fit: contain;
  object-position: center;
}

.submit-btn {
  width: 100%;
  height: 50px;
  margin-top: 16px;
  font-size: 15px;
  letter-spacing: 0.06em;
}

.button-spinner {
  width: 16px;
  height: 16px;
  border: 2px solid rgba(255, 255, 255, 0.35);
  border-top-color: #fff;
  border-radius: 50%;
  animation: spin 0.8s linear infinite;
}


@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-height: 680px) {
  .brand-panel {
    padding-top: 18px;
  }

  .fish-emblem {
    width: 52px;
    height: 52px;
    margin-bottom: 10px;
  }

  h1 {
    font-size: 26px;
  }

  .brand-copy {
    display: none;
  }

  .login-card {
    padding-top: 18px;
  }
}
</style>
