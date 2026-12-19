<template>
  <div class="trajectory">
    <el-row :gutter="16">
      <el-col :span="8">
        <el-card shadow="never">
          <template #header>
            <div class="panel-header">
              <span>会话</span>
              <el-button size="small" :icon="Refresh" @click="loadSessions">刷新</el-button>
            </div>
          </template>

          <el-empty
            v-if="sessions.length === 0"
            description="暂无会话，先发起一次对话"
            :image-size="60"
          />

          <el-menu v-else :default-active="activeSessionId" @select="onSelectSession">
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
              <span>轨迹回放{{ activeSessionId ? ` · ${activeSessionId}` : '' }}</span>
              <div v-if="activeSessionId" class="actions">
                <el-input
                  v-model="forkId"
                  size="small"
                  placeholder="新会话 id"
                  class="fork-input"
                  clearable
                />
                <el-button size="small" type="primary" :disabled="!forkId.trim()" @click="doFork">
                  分叉
                </el-button>
              </div>
            </div>
          </template>

          <el-empty
            v-if="!activeSessionId"
            description="选择左侧会话查看轨迹"
            :image-size="80"
          />
          <el-empty
            v-else-if="records.length === 0"
            description="该会话暂无轨迹记录"
            :image-size="80"
          />

          <el-table v-else :data="records" size="small" max-height="520">
            <el-table-column prop="seq" label="#" width="60" />
            <el-table-column label="时间" width="150">
              <template #default="{ row }">{{ formatTime(row.timestamp) }}</template>
            </el-table-column>
            <el-table-column prop="source" label="来源" width="90" />
            <el-table-column prop="type" label="事件" width="200" />
            <el-table-column label="数据">
              <template #default="{ row }">{{ formatData(row.data) }}</template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh } from '@element-plus/icons-vue'
import {
  forkSession,
  getTrajectory,
  listSessions,
  type SessionSummary,
  type TrajectoryRecord,
} from '@/api/trajectory'

const sessions = ref<SessionSummary[]>([])
const activeSessionId = ref('')
const records = ref<TrajectoryRecord[]>([])
const forkId = ref('')

async function loadSessions() {
  try {
    sessions.value = await listSessions()
  } catch {
    ElMessage.error('加载会话失败')
  }
}

async function onSelectSession(id: string) {
  activeSessionId.value = id
  await loadRecords(id)
}

async function loadRecords(sessionId: string) {
  try {
    records.value = await getTrajectory(sessionId)
  } catch {
    ElMessage.error('加载轨迹失败')
  }
}

async function doFork() {
  const newId = forkId.value.trim()
  if (!activeSessionId.value || !newId) return
  try {
    await forkSession(activeSessionId.value, newId)
    forkId.value = ''
    ElMessage.success('分叉完成')
    await loadSessions()
  } catch {
    ElMessage.error('分叉失败')
  }
}

function formatTime(ts: number): string {
  if (!ts) return '-'
  return new Date(ts).toLocaleString()
}

function formatData(data: Record<string, unknown>): string {
  try {
    return JSON.stringify(data)
  } catch {
    return String(data)
  }
}

onMounted(loadSessions)
</script>

<style scoped>
.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.fork-input {
  width: 180px;
}
</style>
