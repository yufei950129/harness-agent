<template>
  <div class="tasks">
    <el-card shadow="never">
      <template #header>
        <div class="header">
          <span>定时任务</span>
          <el-button
            v-if="auth.hasPermi('task:add')"
            size="small"
            type="primary"
            @click="openCreate"
          >
            新建任务
          </el-button>
        </div>
      </template>

      <el-table :data="tasks" size="small">
        <el-table-column prop="name" label="名称" min-width="120" />
        <el-table-column label="调度" min-width="160">
          <template #default="{ row }">{{ scheduleText(row) }}</template>
        </el-table-column>
        <el-table-column prop="prompt" label="提示词" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-switch
              :model-value="row.enabled"
              :disabled="!auth.hasPermi('task:edit')"
              @change="(v: boolean | string | number) => onToggle(row, Boolean(v))"
            />
          </template>
        </el-table-column>
        <el-table-column label="操作" width="180">
          <template #default="{ row }">
            <el-button
              v-if="auth.hasPermi('task:query')"
              link
              type="primary"
              size="small"
              @click="viewRuns(row)"
            >
              运行记录
            </el-button>
            <el-button
              v-if="auth.hasPermi('task:remove')"
              link
              type="danger"
              size="small"
              @click="onDelete(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>

    <el-dialog v-model="createVisible" title="新建定时任务" width="520px">
      <el-form label-width="90px">
        <el-form-item label="名称">
          <el-input v-model="form.name" placeholder="任务名称" />
        </el-form-item>
        <el-form-item label="调度方式">
          <el-select v-model="form.scheduleMode" style="width: 100%">
            <el-option label="Cron 表达式" value="CRON" />
            <el-option label="固定间隔（rate）" value="FIXED_RATE" />
            <el-option label="固定延迟（delay）" value="FIXED_DELAY" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="form.scheduleMode === 'CRON'" label="Cron">
          <el-input v-model="form.cronExpression" placeholder="0 0 8 * * ?" />
        </el-form-item>
        <el-form-item v-else label="间隔(秒)">
          <el-input-number v-model="form.intervalSeconds" :min="5" />
        </el-form-item>
        <el-form-item label="提示词">
          <el-input v-model="form.prompt" type="textarea" :rows="3" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="form.enabled" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button
          v-if="auth.hasPermi('task:add')"
          type="primary"
          :loading="saving"
          @click="submit"
        >
          创建
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="runsVisible" title="运行记录" width="920px" class="task-runs-dialog">
      <div class="runs-summary">
        <span class="runs-task-name">{{ runsTaskName }}</span>
      </div>
      <el-table
        v-loading="runsLoading"
        :data="runs"
        row-key="id"
        size="small"
        max-height="440"
        empty-text="暂无运行记录"
      >
        <el-table-column type="expand" width="36">
          <template #default="{ row }">
            <div class="run-expand">
              <div class="markdown-body run-markdown" v-html="renderMarkdown(row.resultText || '')"></div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="时间" width="170">
          <template #default="{ row }">{{ formatRunTime(row.runAt) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="96">
          <template #default="{ row }">
            <el-tag :type="row.status === 'SUCCESS' ? 'success' : 'danger'" size="small">
              {{ row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="结果（Markdown）" min-width="360">
          <template #default="{ row }">
            <div class="markdown-body run-markdown run-markdown-preview" v-html="renderMarkdown(row.resultText || '')"></div>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openRunDetail(row)">详情</el-button>
          </template>
        </el-table-column>
      </el-table>
      <ListPager
        v-model:page="runsPage"
        v-model:limit="runsPageSize"
        :total="runsTotal"
        :sizes="[8, 20, 50]"
      />
    </el-dialog>

    <el-dialog v-model="runDetailVisible" title="运行结果" width="840px">
      <div class="run-detail-meta">
        <el-tag :type="runDetail?.status === 'SUCCESS' ? 'success' : 'danger'" size="small">
          {{ runDetail?.status || '-' }}
        </el-tag>
        <span>{{ runDetail ? formatRunTime(runDetail.runAt) : '' }}</span>
      </div>
      <div class="markdown-body run-markdown run-detail-body" v-html="renderMarkdown(runDetail?.resultText || '')"></div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import {
  createTask,
  deleteTask,
  listTaskRuns,
  listTasks,
  toggleTask,
  type ScheduledTask,
  type TaskRun,
} from '@/api/task'
import { renderMarkdown } from '@/utils/markdown'
import ListPager from '@/components/ListPager.vue'
const auth = useAuthStore()
const tasks = ref<ScheduledTask[]>([])
const createVisible = ref(false)
const saving = ref(false)
const runsVisible = ref(false)
const runs = ref<TaskRun[]>([])
const runsLoading = ref(false)
const runsTaskId = ref<number | null>(null)
const runsTaskName = ref('')
const runsPage = ref(1)
const runsPageSize = ref(8)
const runsTotal = ref(0)
const lastLoaded = ref({ page: 1, size: 8 })
const runsRequestSeq = ref(0)
const runDetailVisible = ref(false)
const runDetail = ref<TaskRun | null>(null)
watch([runsPage, runsPageSize], ([page]) => {
  if (!runsVisible.value) return
  if (page === lastLoaded.value.page && runsPageSize.value === lastLoaded.value.size) return
  void loadRuns(page)
})

const form = reactive({
  name: '',
  scheduleMode: 'CRON',
  cronExpression: '0 0 8 * * ?',
  intervalSeconds: 300,
  prompt: '',
  enabled: true,
})

async function load() {
  tasks.value = await listTasks()
}

function openCreate() {
  createVisible.value = true
}

async function submit() {
  if (!form.name || !form.prompt) {
    ElMessage.warning('请填写名称和提示词')
    return
  }
  saving.value = true
  try {
    await createTask({ ...form })
    ElMessage.success('任务已创建')
    createVisible.value = false
    await load()
  } catch {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function onToggle(row: ScheduledTask, enabled: boolean) {
  await toggleTask(row.id, enabled)
  await load()
}

async function onDelete(row: ScheduledTask) {
  await ElMessageBox.confirm(`确定删除任务「${row.name}」？`, '提示', { type: 'warning' })
  await deleteTask(row.id)
  await load()
}

async function viewRuns(row: ScheduledTask) {
  runsTaskId.value = row.id
  runsTaskName.value = row.name
  runsPage.value = 1
  runsPageSize.value = 8
  runsTotal.value = 0
  runs.value = []
  runsVisible.value = true
  await loadRuns(1, true)
}

async function loadRuns(page: number, force = false) {
  if (runsTaskId.value == null) return
  if (!force && page === lastLoaded.value.page && runsPageSize.value === lastLoaded.value.size) {
    return
  }
  const seq = ++runsRequestSeq.value
  runsLoading.value = true
  try {
    const result = await listTaskRuns(runsTaskId.value, page - 1, runsPageSize.value)
    if (seq !== runsRequestSeq.value) return
    runs.value = result.items
    runsTotal.value = result.total
    runsPage.value = result.page + 1
    lastLoaded.value = { page: runsPage.value, size: runsPageSize.value }
  } finally {
    if (seq === runsRequestSeq.value) runsLoading.value = false
  }
}

function openRunDetail(row: TaskRun) {
  runDetail.value = row
  runDetailVisible.value = true
}

function formatRunTime(value: string) {
  if (!value) return '-'
  return new Date(value).toLocaleString()
}

function scheduleText(row: ScheduledTask) {
  if (row.scheduleMode === 'CRON') return `Cron ${row.cronExpression}`
  if (row.scheduleMode === 'FIXED_RATE') return `每 ${row.intervalSeconds} 秒`
  return `延迟 ${row.intervalSeconds} 秒`
}

onMounted(load)
</script>

<style scoped>
.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.runs-summary {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 10px;
  color: var(--text-3);
  font-size: 12px;
}

.runs-task-name {
  color: var(--text-1);
  font-size: 13px;
  font-weight: 600;
}

.run-markdown {
  font-size: 13px;
  line-height: 1.7;
  color: var(--text-2);
  word-break: break-word;
}

.run-markdown-preview {
  max-height: 76px;
  overflow: hidden;
  mask-image: linear-gradient(to bottom, #000 62%, transparent);
}

.run-markdown :deep(> :first-child) {
  margin-top: 0;
}

.run-markdown :deep(> :last-child) {
  margin-bottom: 0;
}

.run-markdown :deep(h1),
.run-markdown :deep(h2),
.run-markdown :deep(h3),
.run-markdown :deep(h4) {
  margin: 14px 0 8px;
  color: var(--text-1);
  line-height: 1.35;
}

.run-markdown :deep(h1) {
  font-size: 18px;
}

.run-markdown :deep(h2) {
  font-size: 16px;
}

.run-markdown :deep(h3) {
  font-size: 14px;
}

.run-markdown :deep(p) {
  margin: 6px 0;
}

.run-markdown :deep(ul),
.run-markdown :deep(ol) {
  margin: 6px 0;
  padding-left: 22px;
}

.run-markdown :deep(li) {
  margin: 2px 0;
}

.run-markdown :deep(code) {
  padding: 1px 5px;
  border-radius: 4px;
  background: var(--bg-soft, rgba(127, 127, 127, 0.12));
  font-size: 12px;
}

.run-markdown :deep(pre) {
  margin: 8px 0;
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--bg-code, rgba(127, 127, 127, 0.1));
  overflow-x: auto;
}

.run-markdown :deep(pre code) {
  padding: 0;
  background: transparent;
}

.run-markdown :deep(table) {
  width: 100%;
  margin: 8px 0;
  border-collapse: collapse;
  font-size: 12px;
}

.run-markdown :deep(th),
.run-markdown :deep(td) {
  padding: 5px 8px;
  border: 1px solid var(--border-1, rgba(127, 127, 127, 0.25));
  text-align: left;
}

.run-markdown :deep(th) {
  background: var(--bg-soft, rgba(127, 127, 127, 0.08));
  color: var(--text-1);
}

.run-markdown :deep(blockquote) {
  margin: 8px 0;
  padding: 2px 12px;
  border-left: 3px solid var(--brand, #10b981);
  color: var(--text-3);
}

.run-expand {
  padding: 6px 14px 14px 50px;
}

.run-detail-meta {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
  color: var(--text-3);
  font-size: 12px;
}

.run-detail-body {
  max-height: 60vh;
  overflow: auto;
}
</style>
