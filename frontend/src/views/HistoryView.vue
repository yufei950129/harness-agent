<template>
  <div class="history">
    <el-row :gutter="16">
      <el-col :span="8">
        <el-card shadow="never">
          <template #header>
            <div class="panel-header">
              <span>历史会话</span>
              <el-button size="small" :icon="Refresh" @click="loadSessions">刷新</el-button>
            </div>
          </template>
          <el-empty v-if="sessions.length === 0" description="暂无会话" :image-size="60" />
          <el-menu v-else :default-active="activeId" @select="selectSession">
            <el-menu-item v-for="s in sessions" :key="s.sessionId" :index="s.sessionId">
              {{ s.title }}
            </el-menu-item>
          </el-menu>
        </el-card>
      </el-col>

      <el-col :span="16">
        <el-card shadow="never">
          <template #header>
            <div class="panel-header">
              <span>对话记录{{ activeTitle ? ` · ${activeTitle}` : '' }}</span>
              <el-button
                v-if="activeId"
                size="small"
                type="primary"
                @click="continueChat"
              >
                继续对话
              </el-button>
            </div>
          </template>
          <el-empty v-if="!activeId" description="选择左侧会话查看" :image-size="80" />
          <div v-else class="conversation">
            <div
              v-for="(m, i) in messages"
              :key="i"
              class="msg-row"
              :class="m.role"
            >
              <div class="bubble">{{ m.content }}</div>
            </div>
            <el-empty v-if="messages.length === 0" description="该会话暂无对话内容" :image-size="80" />
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Refresh } from '@element-plus/icons-vue'
import {
  getTrajectory,
  listSessions,
  type SessionSummary,
  type TrajectoryRecord,
} from '@/api/trajectory'

interface ChatMessage {
  role: 'user' | 'assistant'
  content: string
}

const router = useRouter()
const sessions = ref<SessionSummary[]>([])
const activeId = ref('')
const messages = ref<ChatMessage[]>([])

const activeTitle = computed(
  () => sessions.value.find((s) => s.sessionId === activeId.value)?.title ?? '',
)

async function loadSessions() {
  sessions.value = await listSessions()
}

async function selectSession(id: string) {
  activeId.value = id
  const records: TrajectoryRecord[] = await getTrajectory(id)
  messages.value = records
    .filter((r) => r.type === 'message' && (r.source === 'user' || r.source === 'assistant'))
    .map((r) => ({
      role: r.source as 'user' | 'assistant',
      content: (r.data?.text as string) ?? '',
    }))
}

function continueChat() {
  if (activeId.value) {
    router.push({ path: '/', query: { sessionId: activeId.value } })
  }
}

onMounted(loadSessions)
</script>

<style scoped>
.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.conversation {
  max-height: 560px;
  overflow-y: auto;
}
.msg-row {
  display: flex;
  margin-bottom: 12px;
}
.msg-row.user {
  justify-content: flex-end;
}
.msg-row.assistant {
  justify-content: flex-start;
}
.bubble {
  max-width: 76%;
  padding: 10px 14px;
  border-radius: 8px;
  font-size: 14px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}
.user .bubble {
  background: #409eff;
  color: #fff;
}
.assistant .bubble {
  background: #f4f4f5;
  color: #303133;
}
</style>
