<template>
  <el-dialog
    v-model="visible"
    class="app-settings-dialog"
    width="min(1120px, 94vw)"
    top="3vh"
    :show-close="false"
    append-to-body
    destroy-on-close
  >
    <div class="settings-shell">
      <aside class="settings-sidebar">
        <header class="settings-sidebar-head">
          <h2>设置</h2>
          <button type="button" class="settings-close" aria-label="关闭设置" @click="visible = false">
            ×
          </button>
        </header>

        <el-input
          v-model="search"
          class="settings-search"
          :prefix-icon="Search"
          clearable
          placeholder="搜索设置"
        />

        <nav class="settings-nav">
          <section v-for="section in filteredSections" :key="section.label" class="settings-nav-section">
            <div class="settings-nav-label">{{ section.label }}</div>
            <button
              v-for="item in section.items"
              :key="item.id"
              type="button"
              class="settings-nav-item"
              :class="{ active: activeId === item.id }"
              @click="activeId = item.id"
            >
              <el-icon class="settings-nav-icon"><component :is="item.icon" /></el-icon>
              <span>{{ item.label }}</span>
            </button>
          </section>
          <el-empty v-if="!filteredSections.length" description="没有找到设置项" :image-size="56" />
        </nav>
      </aside>

      <main class="settings-main">
        <header class="settings-main-head">
          <h1>{{ currentItem.label }}</h1>
          <p>{{ currentItem.description }}</p>
        </header>

        <div class="settings-main-body">
          <section v-if="activeId === 'general'" class="settings-block">
            <h3>应用信息</h3>
            <div class="settings-info-grid">
              <div><span>应用</span><strong>Harness Agent</strong></div>
              <div><span>当前账号</span><strong>{{ auth.username || '-' }}</strong></div>
              <div><span>已归档聊天</span><strong>{{ archivedSessions.length }}</strong></div>
              <div><span>会话总数</span><strong>{{ harness.sessions.length }}</strong></div>
            </div>
          </section>

          <section v-else-if="activeId === 'personalization'" class="settings-block theme-settings">
            <div class="theme-preview" :style="{ background: selectedTheme.preview }">
              <span class="theme-preview-badge">永久有效</span>
              <div class="theme-preview-app">
                <aside class="theme-preview-sidebar">
                  <div class="theme-preview-brand">WorkBuddy, 我帮你</div>
                  <span></span><span></span><span></span><span></span><span></span>
                  <div class="theme-preview-lines"></div>
                </aside>
                <div class="theme-preview-main">
                  <div class="theme-preview-tabs">
                    <span>全部任务</span><span>学习辅导</span><span>内容创作</span><span>数据分析</span>
                  </div>
                  <div class="theme-preview-hero">
                    <strong>{{ selectedTheme.label }}</strong>
                    <small>选择一套喜欢的主题，让每次对话都有不同的心情。</small>
                  </div>
                  <div class="theme-preview-compose">
                    <span>今天想让智能体帮你做什么？</span>
                    <i></i>
                  </div>
                </div>
              </div>
            </div>

            <div class="theme-gallery-head">
              <h3>全部主题</h3>
              <el-button
                v-if="pageColor !== DEFAULT_PAGE_COLOR"
                text
                type="primary"
                @click="setPageColor(DEFAULT_PAGE_COLOR)"
              >
                恢复默认
              </el-button>
            </div>
            <div class="theme-gallery">
              <button
                v-for="option in pageColors"
                :key="option.value"
                type="button"
                class="theme-card"
                :class="{ active: pageColor === option.value, disabled: option.disabled }"
                :disabled="option.disabled"
                @click="setPageColor(option.value)"
              >
                <span class="theme-thumb" :style="{ background: option.preview }">
                  <span v-if="pageColor === option.value" class="theme-selected">✓</span>
                </span>
                <span class="theme-label">{{ option.label }}</span>
              </button>
            </div>
          </section>

          <section v-else-if="activeId === 'companion'" class="settings-block companion-settings">
            <div class="companion-topbar">
              <p>
                按下
                <span class="shortcut-key">Alt</span>
                <span class="shortcut-plus">+</span>
                <span class="shortcut-key">Win</span>
                <span class="shortcut-plus">+</span>
                <span class="shortcut-key">P</span>
                ，即可显示并聚焦智能伙伴
              </p>
              <button type="button" class="companion-hide-btn" @click="toggleCompanionVisibility">
                {{ companionVisible ? '隐藏迷你界面' : '显示迷你界面' }}
              </button>
            </div>

            <div v-if="companionVisible" class="companion-hero">
              <div class="companion-stage">
                <MiniCompanionAvatar
                  v-if="activeCompanion?.variant"
                  :variant="activeCompanion.variant"
                  :label="activeCompanion.name"
                  class="companion-stage-avatar"
                />
                <div v-else class="companion-stage-empty">
                  <span>MINI</span>
                </div>

                <div class="companion-dock">
                  <button type="button" title="自定义伙伴" aria-label="自定义伙伴" @click="customizeCompanion">
                    <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
                      <path d="M11.8 3.2 16.8 8.2 7.4 17.6H2.4v-5L11.8 3.2Z" stroke="currentColor" stroke-width="1.5" stroke-linejoin="round" />
                      <path d="m10.3 4.7 5 5M9.2 16.8h8.2" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" />
                    </svg>
                  </button>
                  <button type="button" title="语音模式" aria-label="语音模式" @click="previewCompanionVoice">
                    <span class="voice-wave" aria-hidden="true"><i></i><i></i><i></i><i></i><i></i></span>
                  </button>
                  <button type="button" title="切换智能伙伴" aria-label="切换智能伙伴" @click="cycleCompanion">
                    <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
                      <path d="m6.8 7.2 2.8-2.8 2.8 2.8M12.4 12.8l-2.8 2.8-2.8-2.8" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
                    </svg>
                  </button>
                </div>
              </div>
              <button type="button" class="companion-customize-btn" @click="customizeCompanion">
                自定义
              </button>
            </div>

            <div v-else class="companion-hidden-state">
              <span class="companion-hidden-icon">
                <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
                  <path d="M3 3l18 18M10.6 10.7a2 2 0 0 0 2.7 2.7M9.9 5.2A11.8 11.8 0 0 1 12 5c5.4 0 9 5.4 9 7 0 .8-.8 2.3-2.2 3.7M6.1 6.2C3.9 7.8 3 10.1 3 12c0 1.6 3.6 7 9 7 1.1 0 2.2-.2 3.2-.6" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
                </svg>
              </span>
              <strong>迷你界面已隐藏</strong>
              <p>使用快捷键或右上角按钮可随时重新显示。</p>
            </div>

            <div class="companion-list-head">
              <h3>我的智能伙伴</h3>
              <div class="companion-list-actions">
                <button
                  type="button"
                  class="companion-refresh-btn"
                  title="刷新伙伴列表"
                  aria-label="刷新伙伴列表"
                  :class="{ refreshing: companionRefreshing }"
                  @click="refreshCompanions"
                >
                  <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
                    <path d="M15.8 7.1A6.2 6.2 0 1 0 16 12.6M15.8 7.1V3.4m0 3.7h-3.7" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" />
                  </svg>
                </button>
                <button type="button" class="companion-create-btn" @click="createCompanion">
                  创建智能伙伴
                </button>
              </div>
            </div>

            <div class="companion-grid">
              <button
                key="none"
                type="button"
                class="companion-card"
                :class="{ selected: selectedCompanionId === 'none' }"
                @click="selectCompanion('none')"
              >
                <span class="companion-card-figure">
                  <span class="companion-mini-dock">
                    <i>
                      <svg viewBox="0 0 18 18" fill="none" aria-hidden="true">
                        <path d="M10.8 2.8 15.2 7.2l-8.5 8.5h-4v-4l8.1-8.9Z" stroke="currentColor" stroke-width="1.35" stroke-linejoin="round" />
                      </svg>
                    </i>
                    <i><span class="voice-wave tiny"><b></b><b></b><b></b><b></b></span></i>
                    <i>
                      <svg viewBox="0 0 18 18" fill="none" aria-hidden="true">
                        <path d="m6 7 3-3 3 3M12 11l-3 3-3-3" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round" />
                      </svg>
                    </i>
                  </span>
                </span>
                <strong>无</strong>
                <small>轻量级 Agent 小伙伴</small>
              </button>

              <button
                v-for="companion in companions"
                :key="companion.id"
                type="button"
                class="companion-card"
                :class="{ selected: selectedCompanionId === companion.id }"
                @click="selectCompanion(companion.id)"
              >
                <span class="companion-card-figure">
                  <MiniCompanionAvatar
                    :variant="companion.variant"
                    :label="companion.name"
                    class="companion-card-avatar"
                  />
                  <span v-if="selectedCompanionId === companion.id" class="companion-selected-mark">
                    <svg viewBox="0 0 16 16" fill="none" aria-hidden="true">
                      <path d="m3.5 8.2 2.8 2.8 6.2-6.2" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" />
                    </svg>
                  </span>
                </span>
                <strong>{{ companion.name }}</strong>
                <small>{{ companion.description }}</small>
              </button>
            </div>
          </section>

          <section v-else-if="activeId === 'login-devices'" class="settings-block login-device-settings">
            <div class="login-device-head">
              <div>
                <h3>账号登录设备</h3>
                <p>当前账号 <strong>{{ auth.username || '-' }}</strong> 最近登录的设备记录。</p>
              </div>
              <button
                type="button"
                class="device-refresh-btn"
                :class="{ refreshing: devicesLoading }"
                title="刷新登录设备"
                aria-label="刷新登录设备"
                @click="loadLoginDevices(currentPage - 1)"
              >
                <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
                  <path
                    d="M15.8 7.1A6.2 6.2 0 1 0 16 12.6M15.8 7.1V3.4m0 3.7h-3.7"
                    stroke="currentColor"
                    stroke-width="1.5"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                  />
                </svg>
              </button>
            </div>

            <div v-loading="devicesLoading" class="login-device-table">
              <div class="login-device-table-head">
                <span>登录设备</span>
                <span>登录时间</span>
                <span>IP 地址</span>
                <span>登录地址</span>
              </div>

              <div v-if="loginDevices.length" class="login-device-rows">
                <div
                  v-for="device in loginDevices"
                  :key="device.id"
                  class="login-device-row"
                >
                  <div class="login-device-identity">
                    <span class="login-device-icon">
                      <svg viewBox="0 0 22 22" fill="none" aria-hidden="true">
                        <rect x="3" y="4" width="16" height="11" rx="2" stroke="currentColor" stroke-width="1.45" />
                        <path d="M8 19h6M11 15v4" stroke="currentColor" stroke-width="1.45" stroke-linecap="round" />
                      </svg>
                    </span>
                    <span>
                      <strong>{{ device.deviceName }}</strong>
                      <small>{{ device.browser }} · {{ device.operatingSystem }}</small>
                    </span>
                  </div>
                  <span class="login-device-time">{{ formatDeviceTime(device.loginTime) }}</span>
                  <code class="login-device-ip">{{ device.ipAddress }}</code>
                  <span class="login-device-location" :title="device.loginLocation">
                    <svg viewBox="0 0 18 18" fill="none" aria-hidden="true">
                      <path
                        d="M14.5 7.4c0 4.1-5.5 8.1-5.5 8.1S3.5 11.5 3.5 7.4a5.5 5.5 0 1 1 11 0Z"
                        stroke="currentColor"
                        stroke-width="1.4"
                      />
                      <circle cx="9" cy="7.4" r="1.8" stroke="currentColor" stroke-width="1.4" />
                    </svg>
                    {{ device.loginLocation }}
                  </span>
                </div>
              </div>

              <el-empty
                v-else-if="!devicesLoading"
                description="暂无登录设备记录"
                :image-size="62"
              />
            </div>

            <div v-if="deviceTotal > 0" class="login-device-pagination">
              <span>共 {{ deviceTotal }} 条记录</span>
              <el-pagination
                v-model:current-page="currentPage"
                :page-size="devicePageSize"
                :total="deviceTotal"
                layout="prev, pager, next"
                background
                @current-change="handleDevicePageChange"
              />
            </div>
          </section>

          <section v-else-if="activeId === 'archived'" class="settings-block archived-settings-block">
            <div class="settings-block-head">
              <div>
                <h3>已归档聊天</h3>
                <p>归档聊天不会出现在工作空间和最近会话中。</p>
              </div>
              <span class="settings-count">{{ archivedSessions.length }}</span>
            </div>
            <div v-if="archivedSessions.length" class="settings-archive-list">
              <div v-for="session in archivedSessions" :key="session.sessionId" class="settings-archive-row">
                <button type="button" class="settings-archive-main" @click="openArchived(session)">
                  <strong>{{ session.title }}</strong>
                  <span>{{ session.workspaceName || '默认工作区' }} · {{ formatTime(session.updatedAt) }}</span>
                </button>
                <div class="settings-archive-actions">
                  <el-button
                    v-if="auth.hasPermi('agent:chat:archive')"
                    size="small"
                    @click="restore(session)"
                  >
                    恢复
                  </el-button>
                  <el-button
                    v-if="auth.hasPermi('agent:chat:remove')"
                    size="small"
                    type="danger"
                    plain
                    @click="remove(session)"
                  >
                    删除
                  </el-button>
                </div>
              </div>
            </div>
            <el-empty v-else description="暂无归档聊天" :image-size="70" />
          </section>

          <section v-else-if="activeId === 'notifications'" class="settings-block notification-settings">
            <h3>桌面通知</h3>
            <div class="notification-row">
              <div>
                <strong>轮次完成通知</strong>
                <span>设置任务完成后何时提醒你</span>
              </div>
              <el-select v-model="notificationSettings.turnCompleteMode" style="width: 142px" @change="enableNotifications">
                <el-option label="仅未聚焦时" value="unfocused" />
                <el-option label="总是" value="always" />
                <el-option label="从不" value="never" />
              </el-select>
            </div>
            <div class="notification-row">
              <div>
                <strong>启用权限通知</strong>
                <span>当对话需要你批准工具或操作时提醒</span>
              </div>
              <el-switch v-model="notificationSettings.permissionNotifications" @change="enableNotifications" />
            </div>
            <div class="notification-row">
              <div>
                <strong>启用提问通知</strong>
                <span>当对话等待你补充信息或回答问题时提醒</span>
              </div>
              <el-switch v-model="notificationSettings.questionNotifications" @change="enableNotifications" />
            </div>
            <div class="notification-row">
              <div>
                <strong>启用智能伙伴通知</strong>
                <span>当子智能体或产物任务完成时提醒</span>
              </div>
              <el-switch v-model="notificationSettings.companionNotifications" @change="enableNotifications" />
            </div>
            <div class="notification-row">
              <div>
                <strong>通知提示音</strong>
                <span>任务完成、权限请求和提问时的提示音</span>
              </div>
              <el-select v-model="notificationSettings.sound" style="width: 120px" @change="playNotificationSound">
                <el-option label="默认" value="default" />
                <el-option label="轻柔" value="soft" />
                <el-option label="关闭" value="off" />
              </el-select>
            </div>
          </section>

          <section v-else class="settings-block">
            <h3>{{ currentItem.label }}</h3>
            <p class="settings-placeholder">该设置分类已预留，当前版本暂无可调整项。</p>
          </section>
        </div>
      </main>
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { Component } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Bell,
  Box,
  Grid,
  Microphone,
  Monitor,
  Operation,
  Search,
  Setting,
  User,
} from '@element-plus/icons-vue'
import MiniCompanionAvatar from '@/components/MiniCompanionAvatar.vue'
import { listLoginDevices } from '@/api/auth'
import type { LoginDevice } from '@/api/auth'
import { deleteSession, updateArchived } from '@/api/session'
import type { SessionSummary } from '@/api/trajectory'
import { useAuthStore } from '@/stores/auth'
import { useHarnessStore } from '@/stores/harness'
import { DEFAULT_PAGE_COLOR, usePageColorSettings } from '@/composables/pageColor'
import { useMiniCompanion } from '@/composables/miniCompanion'
import type { CompanionOption, CompanionVariant } from '@/composables/miniCompanion'
import {
  notificationSettings,
  playNotificationSound,
  requestNotificationPermission,
} from '@/composables/notifications'

interface SettingsItem {
  id: string
  label: string
  description: string
  icon: Component
}

interface SettingsSection {
  label: string
  items: SettingsItem[]
}

const props = defineProps<{
  modelValue: boolean
  initialSection?: string
}>()
const emit = defineEmits<{ (event: 'update:modelValue', value: boolean): void }>()
const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value),
})

const router = useRouter()
const auth = useAuthStore()
const harness = useHarnessStore()
const { pageColor, pageColors, selectedTheme, setPageColor } = usePageColorSettings()
const {
  companions,
  selectedCompanionId,
  companionVisible,
  activeCompanion,
  addCompanion,
  cycleCompanion,
  selectCompanion,
  setCompanionVisible,
} = useMiniCompanion()
const search = ref('')
const activeId = ref('general')
const companionRefreshing = ref(false)
const loginDevices = ref<LoginDevice[]>([])
const deviceTotal = ref(0)
const currentPage = ref(1)
const devicePageSize = 8
const devicesLoading = ref(false)

const sections = computed<SettingsSection[]>(() => {
  const dataItems: SettingsItem[] = [
    {
      id: 'login-devices',
      label: '登录设备',
      description: '查看账号登录过的设备、时间和登录位置。',
      icon: Monitor,
    },
  ]
  if (auth.hasPermi('agent:chat:archive')) {
    dataItems.splice(0, 0, {
      id: 'archived',
      label: '已归档聊天',
      description: '查看、恢复或删除已归档的聊天。',
      icon: Box,
    })
  }
  return [
    {
      label: '应用',
      items: [
        { id: 'general', label: '常规', description: '应用基础信息与当前工作区状态。', icon: Setting },
        { id: 'notifications', label: '通知', description: '配置任务与系统通知。', icon: Bell },
        { id: 'voice', label: '语音', description: '配置语音输入与朗读。', icon: Microphone },
        { id: 'configuration', label: '配置', description: '查看运行时配置。', icon: Operation },
        { id: 'personalization', label: '个性化', description: '设置页面颜色与界面偏好。', icon: User },
        {
          id: 'companion',
          label: '迷你界面和智能伙伴',
          description: '选择你的桌面伙伴，并配置迷你界面。',
          icon: Monitor,
        },
      ],
    },
    { label: '数据与隐私', items: dataItems },
    {
      label: '集成',
      items: [
        { id: 'plugins', label: '插件', description: '管理扩展插件。', icon: Grid },
        { id: 'computer-control', label: '电脑操控', description: '配置桌面控制能力。', icon: Monitor },
      ],
    },
  ]
})

const filteredSections = computed(() => {
  const keyword = search.value.trim().toLocaleLowerCase()
  if (!keyword) return sections.value
  return sections.value
    .map((section) => ({
      ...section,
      items: section.items.filter(
        (item) =>
          item.label.toLocaleLowerCase().includes(keyword) ||
          item.description.toLocaleLowerCase().includes(keyword),
      ),
    }))
    .filter((section) => section.items.length)
})

const currentItem = computed(() => {
  for (const section of sections.value) {
    const item = section.items.find((value) => value.id === activeId.value)
    if (item) return item
  }
  return sections.value[0].items[0]
})

const archivedSessions = computed(() =>
  harness.sessions
    .filter((session) => session.archived)
    .sort((left, right) => right.updatedAt - left.updatedAt),
)

watch(filteredSections, (value) => {
  if (!value.some((section) => section.items.some((item) => item.id === activeId.value))) {
    activeId.value = value[0]?.items[0]?.id ?? 'general'
  }
})

watch(activeId, (id) => {
  if (id === 'login-devices') {
    currentPage.value = 1
    void loadLoginDevices(0)
  }
})

watch(visible, (open) => {
  if (open) {
    search.value = ''
    activeId.value = props.initialSection || 'general'
    if (activeId.value === 'login-devices') {
      currentPage.value = 1
      void loadLoginDevices(0)
    }
    void harness.loadSessions()
  }
})

async function openArchived(session: SessionSummary) {
  visible.value = false
  await router.push({ path: '/', query: { sessionId: session.sessionId } })
}

async function restore(session: SessionSummary) {
  await updateArchived(session.sessionId, false)
  await harness.loadSessions()
  ElMessage.success('聊天已恢复')
}

async function remove(session: SessionSummary) {
  try {
    await ElMessageBox.confirm(`删除会话「${session.title}」？此操作不可恢复。`, '删除会话', {
      type: 'warning',
    })
  } catch {
    return
  }
  await deleteSession(session.sessionId)
  await harness.loadSessions()
  ElMessage.success('聊天已删除')
}

async function enableNotifications() {
  const result = await requestNotificationPermission()
  if (result === 'denied') {
    ElMessage.warning('浏览器已拒绝通知权限，请在浏览器站点设置中允许通知')
  } else if (result === 'unsupported') {
    ElMessage.warning('当前浏览器不支持桌面通知')
  }
}

function toggleCompanionVisibility() {
  setCompanionVisible(!companionVisible.value)
  ElMessage.success(companionVisible.value ? '迷你界面已显示' : '迷你界面已隐藏')
}

function previewCompanionVoice() {
  ElMessage.info(
    activeCompanion.value
      ? `${activeCompanion.value.name} 已准备好语音回应`
      : '请先选择一个智能伙伴',
  )
}

async function addCustomCompanion(base?: CompanionOption) {
  let name = ''
  try {
    const result = await ElMessageBox.prompt(
      base ? `基于「${base.name}」创建一个专属伙伴` : '给你的智能伙伴起个名字',
      base ? '自定义智能伙伴' : '创建智能伙伴',
      {
        inputValue: base ? `${base.name} 2` : '我的伙伴',
        inputPattern: /\S+/,
        inputErrorMessage: '请输入伙伴名称',
        confirmButtonText: '保存',
        cancelButtonText: '取消',
      },
    )
    name = result.value.trim()
  } catch {
    return
  }

  const variantCycle: CompanionVariant[] = [
    'codex',
    'dewey',
    'fatfish',
    'fireball',
    'hoots',
    'rocky',
  ]
  const variant = base?.variant ?? variantCycle[companions.value.length % variantCycle.length]
  const companion: CompanionOption = {
    id: `custom-${Date.now()}`,
    name,
    description: base ? `基于 ${base.name} 创建的自定义伙伴` : '你的专属智能伙伴',
    variant,
    custom: true,
  }
  addCompanion(companion)
  ElMessage.success(`智能伙伴「${name}」已创建`)
}

function createCompanion() {
  void addCustomCompanion()
}

function customizeCompanion() {
  void addCustomCompanion(activeCompanion.value)
}

function refreshCompanions() {
  if (companionRefreshing.value) return
  companionRefreshing.value = true
  window.setTimeout(() => {
    companionRefreshing.value = false
    ElMessage.success('智能伙伴列表已刷新')
  }, 650)
}

async function loadLoginDevices(page = 0) {
  if (devicesLoading.value) return
  devicesLoading.value = true
  try {
    const result = await listLoginDevices(page, devicePageSize)
    loginDevices.value = result.items
    deviceTotal.value = result.total
    currentPage.value = result.page + 1
  } finally {
    devicesLoading.value = false
  }
}

function handleDevicePageChange(page: number) {
  void loadLoginDevices(page - 1)
}

function formatDeviceTime(timestamp: string) {
  return new Date(timestamp).toLocaleString('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  })
}

function formatTime(timestamp: number) {
  return new Date(timestamp).toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}
</script>

<style scoped>
.settings-shell {
  display: flex;
  height: min(760px, 82vh);
  overflow: hidden;
  border-radius: 14px;
  background: var(--bg-card);
  color: var(--text-1);
}

.settings-sidebar {
  display: flex;
  width: 304px;
  min-width: 304px;
  flex-direction: column;
  padding: 18px 16px;
  border-right: 1px solid var(--line-soft);
  background: linear-gradient(145deg, var(--bg-sidebar), var(--bg-card) 72%);
}

.settings-sidebar-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.settings-sidebar-head h2 {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
}

.settings-close {
  width: 28px;
  height: 28px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--text-2);
  font-size: 22px;
  cursor: pointer;
}

.settings-close:hover {
  background: var(--bg-hover);
}

.settings-search {
  margin-bottom: 14px;
}

.settings-nav {
  flex: 1;
  overflow-y: auto;
  padding-right: 4px;
}

.settings-nav-section {
  margin-bottom: 18px;
}

.settings-nav-label {
  padding: 0 10px 7px;
  color: var(--text-3);
  font-size: 11.5px;
}

.settings-nav-item {
  display: flex;
  width: 100%;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border: 0;
  border-radius: 9px;
  background: transparent;
  color: var(--text-2);
  font: inherit;
  font-size: 13.5px;
  text-align: left;
  cursor: pointer;
}

.settings-nav-item:hover {
  background: var(--bg-hover);
}

.settings-nav-item.active {
  background: var(--bg-active);
  color: var(--text-1);
  font-weight: 600;
}

.settings-nav-icon {
  width: 20px;
  flex: none;
  color: var(--text-3);
}

.settings-main {
  min-width: 0;
  flex: 1;
  overflow-y: auto;
  background: var(--bg-card);
}

.settings-main-head {
  padding: 28px 34px 22px;
  border-bottom: 1px solid var(--line-soft);
}

.settings-main-head h1 {
  margin: 0;
  font-size: 24px;
  font-weight: 720;
}

.settings-main-head p {
  margin: 7px 0 0;
  color: var(--text-2);
  font-size: 12.5px;
}

.settings-main-body {
  padding: 26px 34px 40px;
}

.settings-block h3 {
  margin: 0 0 10px;
  font-size: 15px;
}

.settings-block p {
  color: var(--text-2);
  font-size: 12.5px;
  line-height: 1.7;
}

.settings-info-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.settings-info-grid > div {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 13px 14px;
  border: 1px solid var(--line);
  border-radius: 10px;
}

.settings-info-grid span {
  color: var(--text-3);
  font-size: 11px;
}

.settings-info-grid strong {
  font-size: 13px;
}

.settings-block-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 18px;
  margin-bottom: 18px;
}

.settings-block-head h3,
.settings-block-head p {
  margin-top: 0;
}

.theme-settings {
  max-width: 920px;
}

.theme-preview {
  position: relative;
  height: 286px;
  margin-bottom: 24px;
  overflow: hidden;
  border: 1px solid rgba(15, 23, 42, 0.08);
  border-radius: 16px;
  padding: 28px 34px;
}

.theme-preview-badge {
  position: absolute;
  top: 14px;
  right: 14px;
  z-index: 2;
  padding: 4px 11px;
  border-radius: 14px;
  background: color-mix(in srgb, var(--bg-card) 82%, transparent);
  color: var(--text-2);
  font-size: 10.5px;
  font-weight: 600;
  backdrop-filter: blur(8px);
}

.theme-preview-app {
  display: flex;
  height: 100%;
  overflow: hidden;
  border: 1px solid rgba(15, 23, 42, 0.1);
  border-radius: 13px;
  background: color-mix(in srgb, var(--bg-card) 90%, transparent);
  box-shadow: 0 16px 44px rgba(15, 23, 42, 0.13);
}

.theme-preview-sidebar {
  display: flex;
  width: 180px;
  flex-direction: column;
  gap: 10px;
  padding: 16px 14px;
  background: color-mix(in srgb, var(--bg-sidebar) 92%, transparent);
  color: var(--text-2);
  font-size: 9px;
}

.theme-preview-brand {
  margin-bottom: 8px;
  font-size: 10px;
  font-weight: 700;
}

.theme-preview-sidebar > span {
  width: 80%;
  height: 4px;
  border-radius: 4px;
  background: var(--line);
}

.theme-preview-lines {
  height: 70px;
  margin-top: auto;
  border-radius: 7px;
  background: repeating-linear-gradient(var(--line-soft) 0 4px,transparent 5px 12px);
}

.theme-preview-main {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  padding: 16px 22px;
}

.theme-preview-tabs {
  display: flex;
  justify-content: center;
  gap: 18px;
  color: var(--text-3);
  font-size: 8px;
}

.theme-preview-hero {
  display: flex;
  flex: 1;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 7px;
  text-align: center;
}

.theme-preview-hero strong {
  color: var(--text-1);
  font-size: 22px;
  font-weight: 750;
}

.theme-preview-hero small {
  color: var(--text-2);
  font-size: 9px;
}

.theme-preview-compose {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 11px 13px;
  border: 1px solid rgba(15, 23, 42, 0.1);
  border-radius: 9px;
  background: color-mix(in srgb, var(--bg-card) 92%, transparent);
  color: var(--text-3);
  font-size: 8px;
}

.theme-preview-compose i {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  background: var(--brand);
}

.theme-gallery-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.theme-gallery-head h3 {
  margin: 0;
}

.theme-gallery {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 16px 14px;
}

.theme-card {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 7px;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--text-2);
  font: inherit;
  font-size: 12px;
  text-align: center;
  cursor: pointer;
}

.theme-card.disabled {
  cursor: default;
  opacity: 0.65;
}

.theme-thumb {
  position: relative;
  display: block;
  width: 100%;
  aspect-ratio: 1.55;
  overflow: hidden;
  border: 2px solid transparent;
  border-radius: 13px;
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.08);
}

.theme-card:hover .theme-thumb {
  transform: translateY(-1px);
}

.theme-card.active .theme-thumb {
  border-color: #18211d;
  box-shadow: 0 0 0 2px var(--bg-card),0 0 0 4px #18211d;
}

.theme-selected {
  position: absolute;
  top: 7px;
  right: 7px;
  display: grid;
  width: 20px;
  height: 20px;
  place-items: center;
  border-radius: 50%;
  background: #1d2823;
  color: #fff;
  font-size: 11px;
}

.theme-label {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.settings-count {
  padding: 3px 9px;
  border-radius: 10px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 11px;
  font-weight: 700;
}

.settings-archive-list {
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.settings-archive-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border: 1px solid var(--line);
  border-radius: 10px;
}

.settings-archive-main {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  gap: 3px;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--text-1);
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.settings-archive-main strong {
  overflow: hidden;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.settings-archive-main span {
  color: var(--text-3);
  font-size: 11px;
}

.settings-archive-actions {
  display: flex;
  flex: none;
  gap: 6px;
}

.settings-placeholder {
  padding: 18px;
  border: 1px dashed var(--line);
  border-radius: 10px;
  background: var(--bg-card-muted);
}

.companion-settings {
  max-width: none;
}

.companion-topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
}

.companion-topbar p {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
  margin: 0;
  color: var(--text-2);
  font-size: 12.5px;
}

.shortcut-key {
  display: inline-grid;
  min-width: 28px;
  height: 23px;
  place-items: center;
  padding: 0 7px;
  border: 1px solid var(--line);
  border-radius: 7px;
  background: var(--bg-card-muted);
  box-shadow: 0 1px 0 color-mix(in srgb, var(--text-1) 9%, transparent);
  color: var(--text-1);
  font-family: var(--hg-mono);
  font-size: 10.5px;
  font-weight: 600;
}

.shortcut-plus {
  color: var(--text-3);
  font-size: 11px;
}

.companion-hide-btn,
.companion-create-btn,
.companion-customize-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 32px;
  padding: 0 13px;
  border: 1px solid transparent;
  border-radius: 9px;
  background: var(--bg-card-muted);
  color: var(--text-1);
  font: inherit;
  font-size: 11.5px;
  font-weight: 500;
  white-space: nowrap;
  cursor: pointer;
  transition:
    background-color 150ms ease,
    border-color 150ms ease,
    transform 150ms ease;
}

.companion-hide-btn:hover,
.companion-create-btn:hover,
.companion-customize-btn:hover {
  border-color: var(--line);
  background: var(--bg-hover);
}

.companion-hide-btn:active,
.companion-create-btn:active,
.companion-customize-btn:active {
  transform: scale(0.97);
}

.companion-customize-btn {
  border-color: var(--line);
  background: var(--bg-card);
}

.companion-hero {
  position: relative;
  display: flex;
  min-height: 250px;
  align-items: center;
  justify-content: center;
  padding: 18px 82px 20px;
}

.companion-stage {
  position: relative;
  display: flex;
  width: 148px;
  height: 168px;
  align-items: flex-start;
  justify-content: center;
}

.companion-stage-avatar {
  width: 132px;
  height: 132px;
}

.companion-stage-empty {
  display: grid;
  width: 104px;
  height: 104px;
  margin-top: 15px;
  place-items: center;
  border: 1px dashed var(--line);
  border-radius: 30px;
  background: var(--bg-card-muted);
  color: var(--text-3);
  font-family: var(--hg-mono);
  font-size: 11px;
  letter-spacing: 0.16em;
}

.companion-dock,
.companion-mini-dock {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 5px;
  border: 1px solid color-mix(in srgb, var(--line) 72%, transparent);
  background: color-mix(in srgb, var(--bg-card) 96%, transparent);
  box-shadow:
    0 9px 26px rgba(30, 36, 42, 0.11),
    0 2px 6px rgba(30, 36, 42, 0.05);
  backdrop-filter: blur(14px);
}

.companion-dock {
  position: absolute;
  left: 50%;
  bottom: -5px;
  transform: translateX(-50%);
  border-radius: 15px;
}

.companion-dock > button,
.companion-mini-dock > i {
  display: grid;
  width: 36px;
  height: 32px;
  place-items: center;
  padding: 0;
  border: 0;
  border-radius: 10px;
  background: transparent;
  color: var(--text-2);
  font: inherit;
  cursor: pointer;
  transition: background-color 150ms ease, color 150ms ease;
}

.companion-dock > button:hover {
  background: var(--bg-hover);
  color: var(--text-1);
}

.companion-dock > button + button::before {
  content: '';
  position: absolute;
}

.companion-dock > button svg,
.companion-mini-dock > i svg {
  width: 18px;
  height: 18px;
}

.voice-wave {
  display: inline-flex;
  height: 18px;
  align-items: center;
  gap: 2px;
}

.voice-wave i {
  display: block;
  width: 2px;
  border-radius: 3px;
  background: currentColor;
  animation: voice-bar 1.25s ease-in-out infinite;
}

.voice-wave i:nth-child(1),
.voice-wave i:nth-child(5) {
  height: 6px;
}

.voice-wave i:nth-child(2),
.voice-wave i:nth-child(4) {
  height: 12px;
  animation-delay: 90ms;
}

.voice-wave i:nth-child(3) {
  height: 17px;
  animation-delay: 180ms;
}

.companion-customize-btn {
  position: absolute;
  right: 0;
  top: 56%;
}

.companion-hidden-state {
  display: flex;
  min-height: 230px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: var(--text-2);
  text-align: center;
}

.companion-hidden-icon {
  display: grid;
  width: 50px;
  height: 50px;
  margin-bottom: 3px;
  place-items: center;
  border-radius: 16px;
  background: var(--bg-card-muted);
  color: var(--text-3);
}

.companion-hidden-icon svg {
  width: 25px;
  height: 25px;
}

.companion-hidden-state strong {
  color: var(--text-1);
  font-size: 13px;
}

.companion-hidden-state p {
  margin: 0;
  font-size: 11.5px;
}

.companion-list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  margin: 10px 0 12px;
  padding-top: 15px;
  border-top: 1px solid var(--line-soft);
}

.companion-list-head h3 {
  margin: 0;
  font-size: 13.5px;
  font-weight: 650;
}

.companion-list-actions {
  display: inline-flex;
  align-items: center;
  gap: 7px;
}

.companion-refresh-btn {
  display: grid;
  width: 30px;
  height: 30px;
  place-items: center;
  padding: 0;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--text-3);
  cursor: pointer;
}

.companion-refresh-btn:hover {
  background: var(--bg-hover);
  color: var(--text-1);
}

.companion-refresh-btn.refreshing svg {
  animation: companion-spin 650ms linear infinite;
}

.companion-refresh-btn svg {
  width: 18px;
  height: 18px;
}

.companion-create-btn {
  border-color: var(--line);
  border-radius: 8px;
  background: var(--bg-card);
  font-size: 11.5px;
}

.companion-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.companion-card {
  position: relative;
  display: flex;
  min-width: 0;
  min-height: 196px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  padding: 16px 16px 15px;
  border: 1px solid var(--line);
  border-radius: 16px;
  background: var(--bg-card);
  color: var(--text-1);
  font: inherit;
  text-align: center;
  cursor: pointer;
  transition:
    border-color 170ms ease,
    box-shadow 170ms ease,
    transform 170ms ease;
}

.companion-card:hover {
  border-color: color-mix(in srgb, var(--brand) 45%, var(--line));
  box-shadow: 0 8px 26px rgba(34, 40, 48, 0.07);
  transform: translateY(-2px);
}

.companion-card.selected {
  border-color: var(--brand);
  box-shadow: 0 0 0 1px var(--brand) inset;
}

.companion-card-figure {
  position: relative;
  display: grid;
  width: 100%;
  height: 104px;
  place-items: center;
  margin-bottom: 5px;
}

.companion-card-avatar {
  width: 88px;
  height: 88px;
}

.companion-selected-mark {
  position: absolute;
  top: 3px;
  right: 4px;
  display: grid;
  width: 21px;
  height: 21px;
  place-items: center;
  border-radius: 50%;
  background: var(--brand);
  color: var(--bg-card);
}

.companion-selected-mark svg {
  width: 12px;
  height: 12px;
}

.companion-card strong {
  overflow: hidden;
  max-width: 100%;
  color: var(--text-1);
  font-size: 12.5px;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.companion-card small {
  display: -webkit-box;
  overflow: hidden;
  max-width: 230px;
  color: var(--text-3);
  font-size: 10.5px;
  line-height: 1.5;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.companion-mini-dock {
  border-radius: 14px;
  box-shadow:
    0 8px 22px rgba(30, 36, 42, 0.1),
    0 2px 5px rgba(30, 36, 42, 0.05);
}

.companion-mini-dock > i {
  width: 32px;
  height: 29px;
  font-style: normal;
}

.voice-wave.tiny {
  height: 15px;
  gap: 1.5px;
}

.voice-wave.tiny b {
  display: block;
  width: 1.5px;
  border-radius: 2px;
  background: currentColor;
}

.voice-wave.tiny b:nth-child(1),
.voice-wave.tiny b:nth-child(4) {
  height: 5px;
}

.voice-wave.tiny b:nth-child(2) {
  height: 11px;
}

.voice-wave.tiny b:nth-child(3) {
  height: 15px;
}

@keyframes voice-bar {
  0%,
  100% {
    transform: scaleY(0.72);
  }
  50% {
    transform: scaleY(1);
  }
}

@keyframes companion-spin {
  to {
    transform: rotate(360deg);
  }
}

@media (max-width: 820px) {
  .companion-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .companion-customize-btn {
    right: 4px;
  }
}

@media (max-width: 560px) {
  .companion-topbar {
    align-items: flex-start;
    flex-direction: column;
  }

  .companion-grid {
    grid-template-columns: 1fr;
  }
}

@media (prefers-reduced-motion: reduce) {
  .voice-wave i,
  .companion-refresh-btn.refreshing svg {
    animation: none;
  }
}

.login-device-settings {
  max-width: none;
}

.login-device-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 18px;
  margin-bottom: 16px;
}

.login-device-head h3 {
  margin-bottom: 4px;
}

.login-device-head p {
  margin: 0;
}

.login-device-head p strong {
  color: var(--text-1);
  font-weight: 650;
}

.device-refresh-btn {
  display: grid;
  width: 31px;
  height: 31px;
  flex: none;
  place-items: center;
  padding: 0;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--bg-card);
  color: var(--text-2);
  cursor: pointer;
  transition: background-color 150ms ease, color 150ms ease;
}

.device-refresh-btn:hover {
  background: var(--bg-hover);
  color: var(--text-1);
}

.device-refresh-btn.refreshing svg {
  animation: companion-spin 650ms linear infinite;
}

.device-refresh-btn svg {
  width: 17px;
  height: 17px;
}

.login-device-table {
  min-height: 250px;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--bg-card);
}

.login-device-table-head,
.login-device-row {
  display: grid;
  grid-template-columns: minmax(190px, 1.4fr) 154px 132px minmax(150px, 1fr);
  align-items: center;
  gap: 14px;
}

.login-device-table-head {
  min-height: 39px;
  padding: 0 16px;
  border-bottom: 1px solid var(--line);
  background: var(--bg-card-muted);
  color: var(--text-3);
  font-size: 10.5px;
  font-weight: 650;
  letter-spacing: 0.02em;
}

.login-device-row {
  min-height: 56px;
  padding: 8px 16px;
  border-bottom: 1px solid var(--line-soft);
  transition: background-color 150ms ease;
}

.login-device-row:last-child {
  border-bottom: 0;
}

.login-device-row:hover {
  background: var(--bg-card-muted);
}

.login-device-identity {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 10px;
}

.login-device-icon {
  display: grid;
  width: 32px;
  height: 32px;
  flex: none;
  place-items: center;
  border-radius: 9px;
  background: var(--brand-tint);
  color: var(--brand);
}

.login-device-icon svg {
  width: 18px;
  height: 18px;
}

.login-device-identity > span:last-child {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
}

.login-device-identity strong {
  overflow: hidden;
  color: var(--text-1);
  font-size: 12px;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.login-device-identity small {
  overflow: hidden;
  color: var(--text-3);
  font-size: 10px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.login-device-time,
.login-device-ip,
.login-device-location {
  min-width: 0;
  color: var(--text-2);
  font-size: 10.5px;
}

.login-device-time {
  white-space: nowrap;
}

.login-device-ip {
  overflow: hidden;
  padding: 3px 6px;
  border-radius: 5px;
  background: var(--code-bg);
  color: var(--text-2);
  font-family: var(--hg-mono);
  font-size: 9.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.login-device-location {
  display: flex;
  align-items: center;
  gap: 5px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.login-device-location svg {
  width: 14px;
  height: 14px;
  flex: none;
  color: var(--brand);
}

.login-device-pagination {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-top: 14px;
  color: var(--text-3);
  font-size: 10.5px;
}

.login-device-pagination :deep(.el-pagination) {
  --el-pagination-button-bg-color: var(--bg-card-muted);
  --el-pagination-hover-color: var(--brand);
}

.login-device-pagination :deep(.el-pager li),
.login-device-pagination :deep(.btn-prev),
.login-device-pagination :deep(.btn-next) {
  min-width: 27px;
  height: 27px;
  border-radius: 7px;
  font-size: 11px;
}

.login-device-table :deep(.el-empty) {
  padding: 40px 0 34px;
}

.login-device-table :deep(.el-empty__description p) {
  color: var(--text-3);
  font-size: 11.5px;
}

@media (max-width: 760px) {
  .login-device-table {
    overflow-x: auto;
  }

  .login-device-table-head,
  .login-device-row {
    min-width: 720px;
  }
}

.notification-settings > h3 {
  margin-bottom: 18px;
}

.notification-row {
  display: flex;
  min-height: 66px;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  padding: 12px 0;
  border-bottom: 1px solid var(--line-soft);
}

.notification-row > div {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 4px;
}

.notification-row strong {
  font-size: 13px;
  font-weight: 600;
}

.notification-row span {
  color: var(--text-3);
  font-size: 11.5px;
  line-height: 1.5;
}

:global(.app-settings-dialog.el-dialog) {
  overflow: hidden;
  padding: 0;
  border-radius: 16px;
  box-shadow: 0 24px 70px rgba(15, 23, 42, 0.22);
}

:global(.app-settings-dialog .el-dialog__header) {
  display: none;
}

:global(.app-settings-dialog .el-dialog__body) {
  padding: 0;
}
</style>
