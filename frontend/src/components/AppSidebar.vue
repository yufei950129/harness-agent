<template>
  <aside class="sidebar" :class="{ 'is-collapsed': sidebarCollapsed }">
    <div class="brand">
      <div class="brand-logo">
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path d="M13 2L4.5 13.5H11L9.5 22 19 10h-6.5L13 2z" fill="#fff" />
        </svg>
      </div>
      <div class="brand-name">Harness Agent</div>
      <div class="brand-actions">
        <button
          class="brand-icon-btn"
          type="button"
          :title="sidebarCollapsed ? '展开侧边栏' : '收起侧边栏'"
          :aria-label="sidebarCollapsed ? '展开侧边栏' : '收起侧边栏'"
          @click="toggleSidebar"
        >
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
            <rect x="2.5" y="3.5" width="15" height="13" rx="2.5" stroke="currentColor" stroke-width="1.4" />
            <path d="M8 3.5V16.5" stroke="currentColor" stroke-width="1.4" />
          </svg>
        </button>
        <button
          class="brand-icon-btn search-trigger"
          :class="{ active: searchOpen }"
          type="button"
          title="搜索"
          aria-label="搜索会话"
          :aria-expanded="searchOpen"
          @click="toggleSearch"
        >
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
            <circle cx="8.7" cy="8.7" r="5.2" stroke="currentColor" stroke-width="1.5" />
            <path d="m12.6 12.6 3.6 3.6" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" />
          </svg>
        </button>
      </div>
    </div>

    <nav class="nav">
      <div
        v-if="auth.hasPermi('agent:chat:use')"
        class="nav-item"
        title="新聊天"
        @click="newChat"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M21 12a8 8 0 0 1-8 8H4l2.2-2.6A8 8 0 1 1 21 12z" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round" /></svg>
        <span>新聊天</span>
      </div>
      <div
        v-if="auth.hasPermi('digital-human:chat:use')"
        class="nav-item"
        :class="{ active: route.path === '/my-digital-human' }"
        title="我的数字人"
        @click="router.push('/my-digital-human')"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <rect x="4" y="4" width="16" height="13" rx="3" stroke="currentColor" stroke-width="1.8" />
          <circle cx="12" cy="9.7" r="2.3" stroke="currentColor" stroke-width="1.8" />
          <path d="M8.2 14.7c.8-1.4 2-2 3.8-2s3 .6 3.8 2M9 20h6M12 17v3" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" />
        </svg>
        <span>我的数字人</span>
      </div>
      <div
        v-if="auth.hasPermi('task:manage')"
        class="nav-item"
        :class="{ active: route.path === '/tasks' }"
        title="定时任务"
        @click="router.push('/tasks')"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true"><circle cx="12" cy="12" r="8.5" stroke="currentColor" stroke-width="1.8" /><path d="M12 7.5V12l3 2" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" /></svg>
        <span>定时任务</span>
      </div>
      <div
        v-if="auth.hasPermi('skill:manage')"
        class="nav-item"
        :class="{ active: route.path === '/skills' }"
        title="技能"
        @click="router.push('/skills')"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M12 3l9 5-9 5-9-5 9-5z" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round" /><path d="M3 13l9 5 9-5" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round" /></svg>
        <span>技能</span>
      </div>
      <div
        v-if="auth.hasPermi('mcp:manage')"
        class="nav-item"
        :class="{ active: route.path === '/mcp' }"
        title="MCP 服务"
        @click="router.push('/mcp')"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <rect x="3" y="4" width="18" height="6" rx="2" stroke="currentColor" stroke-width="1.8" />
          <rect x="3" y="14" width="18" height="6" rx="2" stroke="currentColor" stroke-width="1.8" />
          <path d="M7 7h.01M7 17h.01" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" />
        </svg>
        <span>MCP 服务</span>
      </div>
      <div
        v-if="auth.hasPermi('agent:custom:manage')"
        class="nav-item"
        :class="{ active: route.path === '/agents' }"
        title="自定义智能体"
        @click="router.push('/agents')"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true"><rect x="6" y="6" width="12" height="12" rx="2.5" stroke="currentColor" stroke-width="1.8" /><path d="M9 3v3M15 3v3M9 18v3M15 18v3M3 9h3M3 15h3M18 9h3M18 15h3" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" /></svg>
        <span>自定义智能体</span>
      </div>
      <div
        v-if="auth.hasPermi('prompt:manage')"
        class="nav-item"
        :class="{ active: route.path === '/system-prompt' }"
        title="系统提示词"
        @click="router.push('/system-prompt')"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path d="M5 4.5h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-6l-4.5 3v-3H5a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2Z" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round" />
          <path d="m8 9 2 2-2 2M12.5 13H16" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
        <span>系统提示词</span>
      </div>
      <div
        v-if="auth.hasPermi('knowledge:manage')"
        class="nav-item"
        :class="{ active: route.path === '/knowledge-bases' }"
        title="知识库"
        @click="router.push('/knowledge-bases')"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path d="M12 6.3C9.9 4.7 6.7 4 3 4v12.2c3.7 0 6.9.7 9 2.3 2.1-1.6 5.3-2.3 9-2.3V4c-3.7 0-6.9.7-9 2.3Z" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round" />
          <path d="M12 6.3v12.2" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" />
          <path d="M6.2 7.6c1.6.2 2.9.6 3.8 1.1M6.2 10.6c1.6.2 2.9.6 3.8 1.1" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" />
        </svg>
        <span>知识库</span>
      </div>
      <div
        v-if="auth.hasPermi('my:document:list')"
        class="nav-item"
        :class="{ active: route.path.startsWith('/my-documents') }"
        title="我的文档"
        @click="router.push('/my-documents')"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path d="M5 3.5h9l5 5V20a1.5 1.5 0 0 1-1.5 1.5h-12A1.5 1.5 0 0 1 4 20V5a1.5 1.5 0 0 1 1-1.5Z" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round" />
          <path d="M14 3.5v5h5M8 13h7M8 16.5h5" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
        <span>我的文档</span>
      </div>
      <div
        v-if="auth.hasPermi('gaussian-scene:list')"
        class="nav-item"
        :class="{ active: route.path.startsWith('/gaussian-scenes') }"
        title="3D实景空间"
        @click="router.push('/gaussian-scenes')"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path d="m12 2.8 8.2 4.7v9.1L12 21.3l-8.2-4.7V7.5L12 2.8Z" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round" />
          <path d="m4.2 7.7 7.8 4.5 7.8-4.5M12 12.2v8.7" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
        <span>3D实景空间</span>
      </div>
      <div
        v-if="opsItems.length"
        class="nav-item nav-group-toggle"
        :class="{ active: isOpsRoute }"
        title="运维管理"
        @click="toggleOps"
      >
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <circle cx="12" cy="12" r="3.2" stroke="currentColor" stroke-width="1.8" />
          <path d="M19.4 15a1.7 1.7 0 0 0 .34 1.88l.06.06-2.86 2.86-.06-.06A1.7 1.7 0 0 0 15 19.4a1.7 1.7 0 0 0-1 .6 1.7 1.7 0 0 0-.4 1.1V21h-4v-.09A1.7 1.7 0 0 0 8.6 19.4a1.7 1.7 0 0 0-1.88.34l-.06.06-2.86-2.86.06-.06A1.7 1.7 0 0 0 4.6 15a1.7 1.7 0 0 0-.6-1 1.7 1.7 0 0 0-1.1-.4H3v-4h.09A1.7 1.7 0 0 0 4.6 8.6a1.7 1.7 0 0 0-.34-1.88l-.06-.06L7.06 3.8l.06.06A1.7 1.7 0 0 0 9 4.6a1.7 1.7 0 0 0 1-.6 1.7 1.7 0 0 0 .4-1.1V3h4v.09A1.7 1.7 0 0 0 15.4 4.6a1.7 1.7 0 0 0 1.88-.34l.06-.06 2.86 2.86-.06.06A1.7 1.7 0 0 0 19.4 9c.08.36.3.7.6 1 .3.3.7.44 1.1.4H21v4h-.09A1.7 1.7 0 0 0 19.4 15Z" stroke="currentColor" stroke-width="1.35" stroke-linejoin="round" />
        </svg>
        <span>运维管理</span>
        <svg class="nav-chevron" width="12" height="12" viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path d="M6 9l6 6 6-6" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
      </div>
      <div v-if="opsExpanded && !sidebarCollapsed" class="ops-subnav">
        <div
          v-for="item in opsItems"
          :key="item.path"
          class="nav-subitem"
          :class="{ active: route.path === item.path }"
          @click="router.push(item.path)"
        >
          <span class="nav-subdot"></span>
          <span>{{ item.label }}</span>
        </div>
      </div>
    </nav>

    <div class="group-label">工作空间</div>
    <div class="tree">
      <template v-for="g in workspaceGroups" :key="g.key">
        <el-tooltip :content="g.workspace || '默认工作区'" placement="right" :show-after="80" :hide-after="0">
          <div class="tree-item group-row" @click="toggleGroup(g.key)">
            <svg width="12" height="12" viewBox="0 0 24 24" fill="none" :style="{ transform: collapsed.includes(g.key) ? 'rotate(-90deg)' : 'none', transition: 'transform .18s' }" aria-hidden="true"><path d="M6 9l6 6 6-6" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" /></svg>
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M3 7a2 2 0 0 1 2-2h4l2 2.5h8a2 2 0 0 1 2 2V17a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V7z" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round" /></svg>
            <span class="tree-text">{{ g.name }}</span>
            <span v-if="g.pinned" class="pin-mark" title="已置顶">置顶</span>
            <el-dropdown
              v-if="g.groupId && groupHasActions()"
              trigger="click"
              @command="(command: string) => onGroupCommand(command, g)"
              @click.stop
            >
              <button class="tree-more" type="button" title="分组操作" @click.stop>
                <svg width="15" height="15" viewBox="0 0 20 20" fill="currentColor" aria-hidden="true"><circle cx="4" cy="10" r="1.4" /><circle cx="10" cy="10" r="1.4" /><circle cx="16" cy="10" r="1.4" /></svg>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-if="auth.hasPermi('agent:chat:pin')" command="toggle-pin">
                    {{ g.pinned ? '取消置顶' : '置顶' }}
                  </el-dropdown-item>
                  <el-dropdown-item v-if="auth.hasPermi('chat:group:edit')" command="edit-group">编辑分组</el-dropdown-item>
                  <el-dropdown-item
                    v-if="auth.hasPermi('agent:chat:archive') && (g.sessions.length || g.archivedCount)"
                    command="toggle-archive"
                    divided
                  >
                    {{ g.sessions.length ? '归档聊天' : '恢复聊天' }}
                  </el-dropdown-item>
                  <el-dropdown-item v-if="auth.hasPermi('chat:group:remove')" command="remove-group" divided>移除分组</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </el-tooltip>
        <template v-if="!collapsed.includes(g.key)">
          <div
            v-for="s in g.sessions"
            :key="s.sessionId"
            class="tree-item leaf"
            :style="{ paddingLeft: '22px' }"
            @click="openSession(s.sessionId)"
          >
            <span class="dot"></span>
            <span class="tree-text">{{ s.title }}</span>
            <span v-if="s.pinned" class="pin-mark" title="已置顶">P</span>
            <el-dropdown
              v-if="sessionHasActions()"
              trigger="click"
              @command="(command: string) => onSessionCommand(command, s)"
              @click.stop
            >
              <button class="tree-more" type="button" title="会话操作" @click.stop>
                <svg width="15" height="15" viewBox="0 0 20 20" fill="currentColor" aria-hidden="true"><circle cx="4" cy="10" r="1.4" /><circle cx="10" cy="10" r="1.4" /><circle cx="16" cy="10" r="1.4" /></svg>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item v-if="auth.hasPermi('agent:chat:pin')" command="toggle-pin">{{ s.pinned ? '取消置顶' : '置顶' }}</el-dropdown-item>
                  <el-dropdown-item v-if="auth.hasPermi('agent:chat:rename')" command="rename">重命名</el-dropdown-item>
                  <el-dropdown-item v-if="auth.hasPermi('chat:group:manage')" command="move-group">分组</el-dropdown-item>
                  <el-dropdown-item v-if="auth.hasPermi('agent:chat:archive')" command="archive" divided>归档</el-dropdown-item>
                  <el-dropdown-item v-if="auth.hasPermi('agent:chat:remove')" command="remove" divided>删除任务</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </template>
      </template>
      <div v-if="workspaceGroups.length === 0" class="recent-item">暂无工作空间</div>
    </div>
    <button class="new-group-entry" type="button" @click="openGroupCreate">
      <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
        <path d="M3 6.5A2.5 2.5 0 0 1 5.5 4h3l1.6 2H15a2 2 0 0 1 2 2v6.5a2 2 0 0 1-2 2H5.5A2.5 2.5 0 0 1 3 14V6.5Z" stroke="currentColor" stroke-width="1.45" stroke-linejoin="round" />
        <path d="M10 9v4M8 11h4" stroke="currentColor" stroke-width="1.45" stroke-linecap="round" />
      </svg>
      <span>新建分组</span>
    </button>

    <div class="group-label">最近</div>
    <div class="recent">
      <div v-for="s in activeRecentSessions" :key="s.sessionId" class="recent-item" @click="openSession(s.sessionId)">
        <span class="dot"></span>
        <span class="tree-text">{{ s.title }}</span>
        <span v-if="s.pinned" class="pin-mark" title="已置顶">P</span>
        <el-dropdown
          v-if="sessionHasActions()"
          trigger="click"
          @command="(command: string) => onSessionCommand(command, s)"
          @click.stop
        >
          <button class="tree-more" type="button" title="会话操作" @click.stop>
            <svg width="15" height="15" viewBox="0 0 20 20" fill="currentColor" aria-hidden="true"><circle cx="4" cy="10" r="1.4" /><circle cx="10" cy="10" r="1.4" /><circle cx="16" cy="10" r="1.4" /></svg>
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item v-if="auth.hasPermi('agent:chat:pin')" command="toggle-pin">{{ s.pinned ? '取消置顶' : '置顶' }}</el-dropdown-item>
              <el-dropdown-item v-if="auth.hasPermi('agent:chat:rename')" command="rename">重命名</el-dropdown-item>
              <el-dropdown-item v-if="auth.hasPermi('chat:group:manage')" command="move-group">分组</el-dropdown-item>
              <el-dropdown-item v-if="auth.hasPermi('agent:chat:archive')" command="archive" divided>归档</el-dropdown-item>
              <el-dropdown-item v-if="auth.hasPermi('agent:chat:remove')" command="remove" divided>删除任务</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
      <div v-if="activeRecentSessions.length === 0" class="recent-item">暂无会话</div>
    </div>

    <div class="spacer"></div>
    <div class="user">
      <div class="avatar">{{ initial }}</div>
      <div class="user-name">{{ auth.username }}</div>
      <div class="sidebar-settings">
        <button
          class="settings-trigger"
          type="button"
          title="设置"
          aria-label="打开设置"
          @click="openSettings"
        >
          <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <circle cx="12" cy="12" r="3.2" stroke="currentColor" stroke-width="1.7" />
            <path d="M19.2 13.4a7.6 7.6 0 0 0 .04-2.8l1.7-1.3-1.9-3.3-2 .82a8 8 0 0 0-2.36-1.36L14.4 3h-4.8l-.28 2.46A8 8 0 0 0 6.96 6.8l-2-.82-1.9 3.3 1.7 1.3a7.6 7.6 0 0 0 .04 2.8l-1.74 1.34 1.9 3.3 2.04-.84a8 8 0 0 0 2.3 1.34L9.6 21h4.8l.28-2.48a8 8 0 0 0 2.3-1.34l2.04.84 1.9-3.3-1.72-1.32Z" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
        </button>
      </div>
      <button class="exit" @click="logout">退出</button>
    </div>
  </aside>

  <GlobalSearchDialog v-model="searchOpen" :sessions="harness.sessions" />
  <AppSettingsDialog v-model="settingsDialogVisible" :initial-section="settingsSection" />

  <el-dialog
    v-model="groupDialogVisible"
    :title="editingGroupId ? '编辑分组' : '新建分组'"
    width="380px"
    append-to-body
  >
    <el-input
      v-model="groupName"
      maxlength="40"
      show-word-limit
      placeholder="输入分组名称"
      @keydown.enter.prevent="submitGroup"
    />
    <template #footer>
      <el-button @click="groupDialogVisible = false">取消</el-button>
      <el-button type="primary" :loading="groupCreating" @click="submitGroup">
        {{ editingGroupId ? '保存' : '创建' }}
      </el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="sessionDialogVisible"
    :title="sessionDialogMode === 'rename' ? '重命名会话' : '移动到分组'"
    width="420px"
    append-to-body
  >
    <template v-if="sessionDialogMode === 'rename'">
      <el-input
        v-model="sessionTitleInput"
        maxlength="200"
        show-word-limit
        placeholder="输入会话名称"
        @keydown.enter.prevent="submitSessionDialog"
      />
    </template>
    <template v-else>
      <div class="session-group-picker">
        <button
          type="button"
          class="session-group-option"
          :class="{ selected: targetGroupId === null }"
          @click="targetGroupId = null"
        >
          <span>默认工作区</span>
          <span v-if="targetGroupId === null">✓</span>
        </button>
        <button
          v-for="group in harness.groups"
          :key="group.groupId"
          type="button"
          class="session-group-option"
          :class="{ selected: targetGroupId === group.groupId }"
          @click="targetGroupId = group.groupId"
        >
          <span>{{ group.name }}</span>
          <span v-if="targetGroupId === group.groupId">✓</span>
        </button>
      </div>
      <el-button class="new-group-in-picker" text type="primary" @click="createGroupFromSession">
        ＋ 新建分组
      </el-button>
    </template>
    <template #footer>
      <el-button @click="sessionDialogVisible = false">取消</el-button>
      <el-button type="primary" @click="submitSessionDialog">
        {{ sessionDialogMode === 'rename' ? '保存' : '移动' }}
      </el-button>
    </template>
  </el-dialog>

</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppSettingsDialog from '@/components/AppSettingsDialog.vue'
import GlobalSearchDialog from '@/components/GlobalSearchDialog.vue'
import { useAuthStore } from '@/stores/auth'
import { useHarnessStore } from '@/stores/harness'
import { useNewChatStore } from '@/stores/newChat'
import {
  deleteSession,
  updateArchived,
  updatePinned,
  updateSessionGroup,
  updateSessionTitle,
} from '@/api/session'
import {
  createChatGroup,
  deleteChatGroup,
  updateChatGroup,
  updateChatGroupArchived,
  updateChatGroupPinned,
} from '@/api/chatGroup'
import type { SessionSummary } from '@/api/trajectory'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const harness = useHarnessStore()
const newChatStore = useNewChatStore()

const currentSession = computed(() => (route.query.sessionId as string) || '')
const initial = computed(() => (auth.username || '?').charAt(0).toUpperCase())
const collapsed = ref<string[]>([])
let lastAutoCollapsedSession = ''
const sidebarCollapsed = ref(readSidebarCollapsed())
const searchOpen = ref(false)
const groupDialogVisible = ref(false)
const editingGroupId = ref<string | null>(null)
const groupName = ref('')
const groupCreating = ref(false)
const settingsDialogVisible = ref(false)
const settingsSection = ref('general')
const sessionDialogVisible = ref(false)
const sessionDialogMode = ref<'rename' | 'move'>('rename')
const activeSession = ref<SessionSummary | null>(null)
const sessionTitleInput = ref('')
const targetGroupId = ref<string | null>(null)
const pendingMoveSession = ref<SessionSummary | null>(null)
const opsItems = computed(() =>
  [
    { label: '菜单管理', path: '/system/menus', permission: 'system:menu:list' },
    { label: '系统角色', path: '/system/roles', permission: 'system:role:list' },
    { label: '系统用户', path: '/system/users', permission: 'system:user:list' },
    { label: '部门关系', path: '/system/depts', permission: 'system:dept:list' },
    { label: '模型配置', path: '/system/model', permission: 'system:model:manage' },
    { label: '数字人管理', path: '/system/digital-humans', permission: 'system:digital-human:list' },
    { label: '3D场景管理', path: '/system/gaussian-scenes', permission: 'system:gaussian-scene:list' },
    { label: '授权码管理', path: '/system/access-codes', permission: 'system:access-code:list' },
    { label: '执行排查', path: '/durable', permission: 'durable:view' },
  ].filter((item) => auth.hasPermi(item.permission)),
)
const opsExpanded = ref(readOpsExpanded())

const isOpsRoute = computed(() => route.path.startsWith('/system/'))

function sortSessions(left: SessionSummary, right: SessionSummary) {
  if (Boolean(left.pinned) !== Boolean(right.pinned)) return left.pinned ? -1 : 1
  return right.updatedAt - left.updatedAt
}

const activeRecentSessions = computed(() =>
  harness.sessions.filter((session) => !session.archived).sort(sortSessions),
)

const workspaceGroups = computed(() => {
  const buckets = new Map<
    string,
    {
      workspace: string
      groupId: string | null
      pinned: boolean
      archivedCount: number
      sessions: SessionSummary[]
    }
  >()
  for (const session of activeRecentSessions.value) {
    const workspace = session.workspace || ''
    const key = workspaceBucketKey(workspace)
    const bucket = buckets.get(key) ?? {
      workspace,
      groupId: null,
      pinned: false,
      archivedCount: 0,
      sessions: [],
    }
    bucket.sessions.push(session)
    buckets.set(key, bucket)
  }
  for (const group of harness.groups) {
    const key = workspaceBucketKey(group.workspaceDir)
    if (!buckets.has(key)) {
      buckets.set(key, {
        workspace: group.workspaceDir,
        groupId: group.groupId,
        pinned: group.pinned,
        archivedCount: 0,
        sessions: [],
      })
    } else {
      const bucket = buckets.get(key)
      if (bucket) {
        bucket.groupId = group.groupId
        bucket.pinned = group.pinned
      }
    }
  }
  const groupByKey = new Map(
    harness.groups.map((group) => [workspaceBucketKey(group.workspaceDir), group]),
  )
  for (const [key, bucket] of buckets) {
    bucket.archivedCount = harness.sessions.filter(
      (session) =>
        session.archived &&
        workspaceBucketKey(session.workspace || '') === key,
    ).length
  }
  return Array.from(buckets.entries())
    .map(([key, bucket]) => {
      const sessionLabel = bucket.sessions.find((session) => session.workspaceName)?.workspaceName
      const group = groupByKey.get(key)
      return {
        key,
        workspace: bucket.workspace,
        groupId: bucket.groupId,
        pinned: bucket.pinned,
        archivedCount: bucket.archivedCount,
        name: group?.name ?? sessionLabel ?? workspaceName(bucket.workspace),
        sessions: [...bucket.sessions].sort(sortSessions),
      }
    })
    .sort((left, right) => {
      if (left.pinned !== right.pinned) return left.pinned ? -1 : 1
      const leftPersonal = groupByKey.has(workspaceBucketKey(left.workspace))
      const rightPersonal = groupByKey.has(workspaceBucketKey(right.workspace))
      if (leftPersonal !== rightPersonal) return leftPersonal ? 1 : -1
      return left.name.localeCompare(right.name, 'zh-CN')
    })
})

function normalizePath(path: string) {
  return (path || '').replace(/\\/g, '/').replace(/\/+$/, '')
}

/** 不同历史版本可能记录了 /workspace、相对 .agentscope/workspace 等路径，统一成一个默认分组。 */
function workspaceBucketKey(path: string) {
  const normalized = normalizePath(path).toLocaleLowerCase()
  if (
    !normalized ||
    normalized === 'workspace' ||
    normalized.endsWith('/workspace') ||
    normalized.endsWith('/.agentscope/workspace')
  ) {
    return '__default_workspace__'
  }
  return normalized
}

function readSidebarCollapsed() {
  try {
    return localStorage.getItem('harness-sidebar-collapsed') === '1'
  } catch {
    return false
  }
}

function readOpsExpanded() {
  try {
    const saved = localStorage.getItem('harness-ops-expanded')
    return saved === null ? true : saved === '1'
  } catch {
    return true
  }
}

function toggleOps() {
  const first = opsItems.value[0]
  if (!first) return
  if (sidebarCollapsed.value) {
    router.push(first.path)
    return
  }
  opsExpanded.value = !opsExpanded.value
  try {
    localStorage.setItem('harness-ops-expanded', opsExpanded.value ? '1' : '0')
  } catch {
    // 本地存储不可用时保留页面内状态。
  }
}

watch(sidebarCollapsed, (value) => {
  try {
    localStorage.setItem('harness-sidebar-collapsed', value ? '1' : '0')
  } catch {
    // 本地存储不可用时仍保留当前页面内的状态。
  }
})

watch(
  () => route.path,
  (path) => {
    if (path.startsWith('/system/')) opsExpanded.value = true
  },
  { immediate: true },
)

function toggleSidebar() {
  sidebarCollapsed.value = !sidebarCollapsed.value
  if (sidebarCollapsed.value) searchOpen.value = false
}

function toggleSearch() {
  searchOpen.value = true
}

function workspaceName(path: string) {
  if (!path) return '默认工作区'
  const normalized = normalizePath(path).toLocaleLowerCase()
  if (
    normalized === 'workspace' ||
    normalized.endsWith('/workspace') ||
    normalized.endsWith('/.agentscope/workspace')
  ) {
    return '默认工作区'
  }
  const trimmed = path.replace(/[\\/]+$/, '')
  const idx = Math.max(trimmed.lastIndexOf('\\'), trimmed.lastIndexOf('/'))
  return idx >= 0 ? trimmed.slice(idx + 1) || trimmed : trimmed
}

function openGroupCreate() {
  editingGroupId.value = null
  groupName.value = ''
  groupDialogVisible.value = true
}

function openGroupEdit(group: { groupId: string | null; name: string }) {
  if (!group.groupId) return
  editingGroupId.value = group.groupId
  groupName.value = group.name
  groupDialogVisible.value = true
}

async function submitGroup() {
  const name = groupName.value.trim()
  if (!name) {
    ElMessage.warning('请输入分组名称')
    return
  }
  groupCreating.value = true
  try {
    const creating = !editingGroupId.value
    if (editingGroupId.value) {
      await updateChatGroup(editingGroupId.value, name)
    } else {
      await createChatGroup(name)
    }
    await harness.loadGroups()
    groupDialogVisible.value = false
    ElMessage.success(editingGroupId.value ? '分组已更新' : '分组已创建')
    editingGroupId.value = null
    if (creating && pendingMoveSession.value) {
      const session = pendingMoveSession.value
      pendingMoveSession.value = null
      openMoveSession(session)
    }
  } catch {
    // 拦截器已提示
  } finally {
    groupCreating.value = false
  }
}

function groupHasActions() {
  return Boolean(
    auth.hasPermi('agent:chat:pin') ||
      auth.hasPermi('agent:chat:archive') ||
      auth.hasPermi('chat:group:edit') ||
      auth.hasPermi('chat:group:remove'),
  )
}

function sessionHasActions() {
  return Boolean(
    auth.hasPermi('agent:chat:pin') ||
      auth.hasPermi('agent:chat:rename') ||
      auth.hasPermi('chat:group:manage') ||
      auth.hasPermi('agent:chat:archive') ||
      auth.hasPermi('agent:chat:remove'),
  )
}

async function onGroupCommand(
  command: string,
  group: {
    groupId: string | null
    name: string
    pinned: boolean
    archivedCount: number
    sessions: SessionSummary[]
  },
) {
  if (!group.groupId) return
  if (command === 'toggle-pin') {
    await updateChatGroupPinned(group.groupId, !group.pinned)
    await harness.loadGroups()
    return
  }
  if (command === 'edit-group') {
    openGroupEdit(group)
    return
  }
  if (command === 'toggle-archive') {
    const archived = group.sessions.length > 0
    await updateChatGroupArchived(group.groupId, archived)
    if (archived && group.sessions.some((session) => session.sessionId === currentSession.value)) {
      await router.push({ path: '/' })
    }
    await harness.loadSessions()
    ElMessage.success(archived ? '分组聊天已归档' : '分组聊天已恢复')
    return
  }
  if (command === 'remove-group') {
    try {
      await ElMessageBox.confirm(
        `移除分组「${group.name}」？分组内对话会迁回默认工作区，聊天记录不会删除。`,
        '移除分组',
        { type: 'warning', confirmButtonText: '移除' },
      )
    } catch {
      return
    }
    await deleteChatGroup(group.groupId)
    if (group.sessions.some((session) => session.sessionId === currentSession.value)) {
      await router.push({ path: '/' })
    }
    await Promise.all([harness.loadGroups(), harness.loadSessions()])
    ElMessage.success('分组已移除')
  }
}

function currentGroupId(session: SessionSummary) {
  const sessionWorkspace = normalizePath(session.workspace || '').toLocaleLowerCase()
  return (
    harness.groups.find(
      (group) =>
        normalizePath(group.workspaceDir).toLocaleLowerCase() === sessionWorkspace,
    )?.groupId ?? null
  )
}

function openRenameSession(session: SessionSummary) {
  activeSession.value = session
  sessionDialogMode.value = 'rename'
  sessionTitleInput.value = session.title
  sessionDialogVisible.value = true
}

function openMoveSession(session: SessionSummary) {
  activeSession.value = session
  sessionDialogMode.value = 'move'
  targetGroupId.value = currentGroupId(session)
  sessionDialogVisible.value = true
}

async function onSessionCommand(command: string, session: SessionSummary) {
  if (command === 'toggle-pin') {
    await updatePinned(session.sessionId, !session.pinned)
    await harness.loadSessions()
    return
  }
  if (command === 'rename') {
    openRenameSession(session)
    return
  }
  if (command === 'move-group') {
    openMoveSession(session)
    return
  }
  if (command === 'archive' || command === 'unarchive') {
    const archived = command === 'archive'
    await updateArchived(session.sessionId, archived)
    if (archived && session.sessionId === currentSession.value) {
      await router.push({ path: '/' })
    }
    await harness.loadSessions()
    ElMessage.success(archived ? '聊天已归档' : '聊天已恢复')
    return
  }
  if (command === 'remove') {
    await removeSession(session)
  }
}

async function submitSessionDialog() {
  const session = activeSession.value
  if (!session) return
  if (sessionDialogMode.value === 'rename') {
    const title = sessionTitleInput.value.trim()
    if (!title) {
      ElMessage.warning('请输入会话名称')
      return
    }
    await updateSessionTitle(session.sessionId, title)
    ElMessage.success('会话已重命名')
  } else {
    await updateSessionGroup(session.sessionId, targetGroupId.value)
    if (session.sessionId === currentSession.value) await router.push({ path: '/' })
    ElMessage.success('会话分组已更新')
  }
  sessionDialogVisible.value = false
  await Promise.all([harness.loadSessions(), harness.loadGroups()])
}

function createGroupFromSession() {
  pendingMoveSession.value = activeSession.value
  sessionDialogVisible.value = false
  openGroupCreate()
}

function toggleGroup(key: string) {
  collapsed.value = collapsed.value.includes(key)
    ? collapsed.value.filter((item) => item !== key)
    : [...collapsed.value, key]
}

/** 当前会话位于靠下的分组时，只收起它上方的分组；每个会话只自动整理一次。 */
function autoCollapseGroupsForCurrentSession() {
  const sessionId = currentSession.value
  if (!sessionId || lastAutoCollapsedSession === sessionId) return

  const activeIndex = workspaceGroups.value.findIndex((group) =>
    group.sessions.some((session) => session.sessionId === sessionId),
  )
  if (activeIndex < 0) return

  lastAutoCollapsedSession = sessionId
  const above = workspaceGroups.value
    .slice(0, activeIndex)
    .map((group) => group.key)
  const active = workspaceGroups.value[activeIndex]
  collapsed.value = [
    ...new Set([...collapsed.value, ...above]),
  ].filter((key) => key !== active.key)
}

function newChat() {
  newChatStore.open()
}

async function openSession(sessionId: string) {
  await router.push({ path: '/', query: { sessionId } })
}

async function removeSession(session: SessionSummary) {
  try {
    await ElMessageBox.confirm(`删除会话「${session.title}」？此操作不可恢复。`, '提示', {
      type: 'warning',
    })
  } catch {
    return
  }
  await deleteSession(session.sessionId)
  if (session.sessionId === currentSession.value) {
    await router.push({ path: '/' })
  }
  await harness.loadSessions()
}

async function logout() {
  await auth.logout()
  router.push('/login')
}

function openSettings() {
  settingsSection.value = 'general'
  settingsDialogVisible.value = true
}

function handleOpenSettings(event: Event) {
  const detail = (event as CustomEvent<{ section?: string }>).detail
  settingsSection.value = detail?.section || 'general'
  settingsDialogVisible.value = true
}

onMounted(async () => {
  window.addEventListener('harness:open-settings', handleOpenSettings)
  await Promise.allSettled([
    auth.loadProfile(),
    harness.loadSessions(),
    harness.loadGroups(),
  ])
})

onBeforeUnmount(() => {
  window.removeEventListener('harness:open-settings', handleOpenSettings)
})

watch(
  () => route.fullPath,
  () => {
    harness.loadSessions()
  },
)

watch(
  [currentSession, workspaceGroups],
  () => autoCollapseGroupsForCurrentSession(),
  { immediate: true },
)
</script>

<style scoped>
.sidebar .brand {
  align-items: center;
}

.group-row .tree-more {
  margin-left: auto;
}

.tree-more {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  padding: 0;
  border: 0;
  border-radius: 5px;
  background: transparent;
  color: var(--text-3);
  opacity: 0;
  cursor: pointer;
  transition: opacity 120ms ease, background 120ms ease, color 120ms ease;
}

.tree-more:hover {
  background: rgba(15, 23, 42, 0.08);
  color: var(--text-1);
}

.tree-item:hover .tree-more,
.recent-item:hover .tree-more,
.tree-more:focus-visible {
  opacity: 1;
}

.pin-mark {
  flex: none;
  color: var(--brand);
  font-size: 10px;
  font-weight: 700;
}

.settings-trigger {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  flex: none;
  padding: 0;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--text-3);
  cursor: pointer;
  transition: background 150ms ease, color 150ms ease, transform 150ms ease;
}

.settings-trigger svg {
  width: 18px;
  height: 18px;
}

.settings-trigger:hover {
  background: var(--bg-hover);
  color: var(--text-1);
}

.settings-trigger:active {
  transform: scale(0.95);
}

.session-group-picker {
  display: flex;
  max-height: 280px;
  flex-direction: column;
  gap: 4px;
  overflow-y: auto;
}

.session-group-option {
  display: flex;
  width: 100%;
  align-items: center;
  justify-content: space-between;
  padding: 9px 11px;
  border: 1px solid transparent;
  border-radius: 7px;
  background: var(--bg-card-muted);
  color: var(--text-1);
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.session-group-option:hover {
  background: var(--bg-hover);
}

.session-group-option.selected {
  border-color: var(--brand);
  background: var(--brand-pill);
  color: var(--brand);
}

.new-group-in-picker {
  margin-top: 8px;
}

.sidebar .brand-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.brand-actions {
  display: flex;
  align-items: center;
  gap: 2px;
  margin-left: auto;
  flex: none;
}

.brand-icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  padding: 0;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--text-2);
  cursor: pointer;
  transition:
    background 150ms ease,
    color 150ms ease,
    transform 150ms ease;
}

.brand-icon-btn svg {
  width: 17px;
  height: 17px;
}

.brand-icon-btn:hover {
  background: var(--bg-hover);
  color: var(--text-1);
}

.brand-icon-btn:active {
  transform: scale(0.95);
}

.brand-icon-btn:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: 1px;
}

.brand-icon-btn.active {
  background: var(--brand-pill);
  color: var(--brand);
}

.new-group-entry {
  display: flex;
  width: 100%;
  align-items: center;
  gap: 8px;
  margin: 2px 0 4px;
  padding: 7px 8px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--text-2);
  font: inherit;
  font-size: 12.5px;
  text-align: left;
  cursor: pointer;
}

.new-group-entry svg {
  width: 16px;
  height: 16px;
  flex: none;
}

.new-group-entry:hover {
  background: var(--bg-hover);
  color: var(--text-1);
}

.nav-group-toggle .nav-chevron {
  margin-left: auto;
  transition: transform 160ms ease;
}

.nav-group-toggle.active .nav-chevron {
  transform: rotate(180deg);
}

.ops-subnav {
  display: flex;
  flex-direction: column;
  gap: 1px;
  margin: 1px 0 4px 20px;
  padding-left: 10px;
  border-left: 1px solid var(--line);
}

.nav-subitem {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 9px;
  border-radius: 7px;
  color: var(--text-2);
  font-size: 12.5px;
  cursor: pointer;
  transition:
    background 150ms ease,
    color 150ms ease;
}

.nav-subitem:hover {
  background: var(--bg-hover);
  color: var(--text-1);
}

.nav-subitem.active {
  background: var(--brand-pill);
  color: var(--brand);
  font-weight: 600;
}

.nav-subdot {
  width: 5px;
  height: 5px;
  flex: none;
  border-radius: 50%;
  background: currentColor;
  opacity: 0.55;
}

.sidebar.is-collapsed {
  width: 80px;
  min-width: 80px;
  padding: 16px 8px;
}

.sidebar.is-collapsed .brand {
  justify-content: center;
  gap: 4px;
  padding-right: 0;
  padding-left: 0;
}

.sidebar.is-collapsed .brand-name,
.sidebar.is-collapsed .search-trigger,
.sidebar.is-collapsed .group-label,
.sidebar.is-collapsed .tree,
.sidebar.is-collapsed .recent,
.sidebar.is-collapsed .new-group-entry,
.sidebar.is-collapsed .ops-subnav,
.sidebar.is-collapsed .user-name,
.sidebar.is-collapsed .sidebar-settings,
.sidebar.is-collapsed .exit {
  display: none;
}

.sidebar.is-collapsed .nav-item {
  justify-content: center;
  padding-right: 0;
  padding-left: 0;
}

.sidebar.is-collapsed .nav-item > span {
  display: none;
}

.sidebar.is-collapsed .nav-group-toggle .nav-chevron {
  display: none;
}

.sidebar.is-collapsed .user {
  justify-content: center;
  gap: 0;
}

.sidebar.is-collapsed .avatar {
  margin: 0 auto;
}
</style>
