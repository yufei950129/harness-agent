<template>
  <div class="hg-view durable-page">
    <header class="page-head">
      <div>
        <h1>Durable 执行排查</h1>
        <p>按 Session → Thread → Turn → Run → Step 下钻，查看并控制真实执行。</p>
      </div>
      <div class="head-actions">
        <el-button :loading="loading" @click="refreshAll">刷新</el-button>
      </div>
    </header>

    <section class="stats">
      <div class="stat">
        <div class="stat-label">Sessions</div>
        <div class="stat-value">{{ sessions.length }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">Threads</div>
        <div class="stat-value primary">{{ threads.length }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">Turns</div>
        <div class="stat-value">{{ turns.length }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">Runs / Steps</div>
        <div class="stat-value">{{ runs.length }} / {{ steps.length }}</div>
      </div>
    </section>

    <div class="durable-layout">
      <aside class="card session-panel">
        <div class="panel-title">
          <span>业务会话</span>
          <div class="panel-actions">
            <el-tag size="small" type="info">{{ sessions.length }}</el-tag>
            <el-button
              v-if="auth.hasPermi('durable:control') && selectedSessionId"
              size="small"
              @click="closeSelectedSession"
            >
              关闭
            </el-button>
          </div>
        </div>
        <div class="session-list">
          <button
            v-for="session in sessions"
            :key="session.key.sessionId"
            type="button"
            class="session-item"
            :class="{ active: session.key.sessionId === selectedSessionId }"
            @click="selectSession(session.key.sessionId)"
          >
            <span class="session-id">{{ session.key.sessionId }}</span>
            <span class="session-meta">
              {{ session.primaryThreadId }} · {{ session.status }}
            </span>
          </button>
          <el-empty v-if="!sessions.length" description="暂无 Durable Session" :image-size="60" />
        </div>
      </aside>

      <main v-if="selectedSessionId" class="detail-column">
        <section class="card">
          <div class="panel-title">
            <span>Session · {{ selectedSessionId }}</span>
            <el-button
              v-if="auth.hasPermi('durable:control')"
              size="small"
              @click="addThread"
            >
              新建 Thread
            </el-button>
          </div>
          <div class="thread-list">
            <button
              v-for="thread in threads"
              :key="thread.definition.key.threadId"
              type="button"
              class="thread-item"
              :class="{ active: thread.definition.key.threadId === selectedThreadId }"
              @click="selectThread(thread.definition.key.threadId)"
            >
              <span>{{ thread.definition.key.threadId }}</span>
              <span class="muted">{{ thread.definition.binding.definitionVersion }}</span>
              <el-tag size="small" :type="thread.status === 'OPEN' ? 'success' : 'info'">
                {{ thread.status }}
              </el-tag>
            </button>
          </div>
        </section>

        <section class="card">
          <div class="panel-title">
            <span>Turn 时间线</span>
            <div class="panel-actions">
              <el-button size="small" @click="loadEvents">查看事件</el-button>
              <el-button
                v-if="auth.hasPermi('durable:control') && selectedThreadId"
                size="small"
                @click="closeSelectedThread"
              >
                关闭 Thread
              </el-button>
            </div>
          </div>
          <el-table
            :data="turns"
            size="small"
            highlight-current-row
            @current-change="onTurnChanged"
          >
            <el-table-column prop="turnId" label="Turn ID" min-width="220" show-overflow-tooltip />
            <el-table-column prop="status" label="状态" width="110">
              <template #default="{ row }">
                <el-tag size="small" :type="turnTag(row.status)">{{ row.status }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="revision" label="Revision" width="90" align="center" />
            <el-table-column label="等待" min-width="140" show-overflow-tooltip>
              <template #default="{ row }">{{ compactJson(row.waiting) }}</template>
            </el-table-column>
          </el-table>
        </section>

        <section v-if="selectedTurn" class="card">
          <div class="panel-title">
            <span>Turn · {{ selectedTurn.turnId }}</span>
            <div class="panel-actions">
              <el-button
                v-if="canControl"
                size="small"
                type="warning"
                @click="pauseTurn"
              >
                暂停
              </el-button>
              <el-button
                v-if="canControl && selectedTurn.status === 'PAUSED'"
                size="small"
                type="success"
                @click="resumeTurn"
              >
                恢复
              </el-button>
              <el-button v-if="canControl" size="small" @click="steerTurn">追加要求</el-button>
              <el-button v-if="canControl" size="small" @click="injectTurn">注入</el-button>
              <el-button v-if="canControl" size="small" @click="withdrawSignal">撤回信号</el-button>
              <el-button v-if="canControl" size="small" @click="sendSignal">发送信号</el-button>
              <el-button v-if="canControl" size="small" type="danger" @click="cancelTurn">
                取消
              </el-button>
            </div>
          </div>

          <div class="turn-summary">
            <div><span>状态</span><strong>{{ selectedTurn.status }}</strong></div>
            <div><span>Revision</span><strong>{{ selectedTurn.revision }}</strong></div>
            <div><span>Input Revision</span><strong>{{ selectedTurn.inputRevision }}</strong></div>
            <div><span>Cancel Requested</span><strong>{{ selectedTurn.cancellationRequested }}</strong></div>
          </div>

          <div v-if="interactions.length" class="interaction-box">
            <div class="sub-title">待处理交互</div>
            <div v-for="item in interactions" :key="item.id" class="interaction-item">
              <div>
                <strong>{{ item.kind }}</strong>
                <span class="muted">{{ item.id }}</span>
                <div class="muted">{{ compactJson(item.call) }}</div>
              </div>
              <div v-if="canControl" class="panel-actions">
                <template v-if="item.kind === 'confirmation'">
                  <el-button size="small" type="success" @click="respondInteraction(item, true)">
                    同意
                  </el-button>
                  <el-button size="small" type="danger" @click="respondInteraction(item, false)">
                    拒绝
                  </el-button>
                </template>
                <el-button v-else size="small" type="primary" @click="respondTool(item)">
                  提交工具结果
                </el-button>
              </div>
            </div>
          </div>
        </section>

        <section v-if="selectedTurn" class="card">
          <div class="panel-title">
            <span>Run / Step</span>
            <span class="muted">{{ runs.length }} Runs</span>
          </div>
          <el-table :data="runs" size="small" highlight-current-row @current-change="onRunChanged">
            <el-table-column prop="runId" label="Run ID" min-width="220" show-overflow-tooltip />
            <el-table-column prop="status" label="状态" width="100" />
            <el-table-column prop="owner" label="Owner" min-width="150" show-overflow-tooltip />
            <el-table-column prop="outcome" label="Outcome" min-width="120" show-overflow-tooltip />
            <el-table-column label="耗时" width="110">
              <template #default="{ row }">{{ duration(row.startedAt, row.endedAt) }}</template>
            </el-table-column>
          </el-table>

          <div class="sub-title">Steps</div>
          <el-table :data="steps" size="small">
            <el-table-column prop="index" label="#" width="55" />
            <el-table-column prop="stepId" label="Step ID" min-width="210" show-overflow-tooltip />
            <el-table-column prop="phase" label="阶段" width="110" />
            <el-table-column prop="status" label="状态" width="100" />
            <el-table-column prop="resumedFromStepId" label="恢复来源" min-width="170" show-overflow-tooltip />
            <el-table-column label="耗时" width="100">
              <template #default="{ row }">{{ duration(row.startedAt, row.endedAt) }}</template>
            </el-table-column>
          </el-table>
        </section>

        <section class="card">
          <div class="panel-title">
            <span>Checkpoint</span>
            <span class="muted">{{ checkpoints.length }}</span>
          </div>
          <div v-if="checkpoints.length" class="checkpoint-list">
            <div v-for="item in checkpoints" :key="item.position" class="checkpoint-row">
              <span>#{{ item.position }}</span>
              <span class="muted">{{ item.stateVersion }}</span>
              <div v-if="auth.hasPermi('durable:checkpoint')" class="panel-actions">
                <el-button size="small" @click="restoreCheckpoint(item)">恢复</el-button>
                <el-button size="small" @click="forkThread(item)">Fork Thread</el-button>
                <el-button size="small" @click="forkSession(item)">Fork Session</el-button>
              </div>
            </div>
          </div>
          <div v-else class="muted">当前 Thread 暂无 Checkpoint。</div>
        </section>
      </main>
    </div>

    <el-dialog v-model="jsonVisible" title="Durable 事件" width="900px">
      <pre class="json-view">{{ prettyJson(jsonValue) }}</pre>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  closeDurableThread,
  closeDurableSession,
  controlDurableTurn,
  createDurableThread,
  durableCapabilities,
  forkDurableSession,
  forkDurableThread,
  getDurableSession,
  getDurableTurn,
  getDurableTurnProgress,
  listDurableCheckpoints,
  listDurableEvents,
  listDurableInteractions,
  listDurableRuns,
  listDurableSessions,
  listDurableSteps,
  listDurableThreads,
  listDurableTurns,
  respondDurableTool,
  restoreDurableCheckpoint,
  signalDurableTurn,
  type DurableCheckpoint,
  type DurableInteraction,
  type DurableRunView,
  type DurableSessionView,
  type DurableStepView,
  type DurableThreadView,
  type DurableTurnView,
} from '@/api/durable'
import { useAuthStore } from '@/stores/auth'
import {
  beginDurableAction,
  completeDurableAction,
} from '@/utils/durableActions'

const auth = useAuthStore()
const loading = ref(false)
const sessions = ref<DurableSessionView[]>([])
const selectedSessionId = ref('')
const threads = ref<DurableThreadView[]>([])
const selectedThreadId = ref('')
const turns = ref<DurableTurnView[]>([])
const selectedTurn = ref<DurableTurnView | null>(null)
const runs = ref<DurableRunView[]>([])
const steps = ref<DurableStepView[]>([])
const interactions = ref<DurableInteraction[]>([])
const checkpoints = ref<DurableCheckpoint[]>([])
const progress = ref<unknown>(null)
const jsonVisible = ref(false)
const jsonValue = ref<unknown>(null)
let refreshTimer = 0
/** 每次选择 Session / Thread / Turn 都递增；只有最新选择可以回写页面状态。 */
let selectionRevision = 0

const canControl = computed(
  () => auth.hasPermi('durable:control') && !!selectedTurn.value,
)

async function refreshAll() {
  loading.value = true
  try {
    await durableCapabilities()
    const page = await listDurableSessions(undefined, 100)
    sessions.value = page.items
    const keep = sessions.value.some((item) => item.key.sessionId === selectedSessionId.value)
    if (!keep) selectedSessionId.value = sessions.value[0]?.key.sessionId ?? ''
    if (selectedSessionId.value) await selectSession(selectedSessionId.value)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : 'Durable 服务不可用')
  } finally {
    loading.value = false
  }
}

async function selectSession(sessionId: string) {
  const revision = ++selectionRevision
  selectedSessionId.value = sessionId
  selectedThreadId.value = ''
  selectedTurn.value = null
  threads.value = []
  turns.value = []
  checkpoints.value = []
  runs.value = []
  steps.value = []
  interactions.value = []
  progress.value = null
  await getDurableSession(sessionId)
  if (revision !== selectionRevision || selectedSessionId.value !== sessionId) return
  const page = await listDurableThreads(sessionId, undefined, 100)
  if (revision !== selectionRevision || selectedSessionId.value !== sessionId) return
  threads.value = page.items
  const preferred =
    threads.value.find((item) => item.definition.key.threadId === 'main') ??
    threads.value[0]
  selectedThreadId.value = preferred?.definition.key.threadId ?? ''
  if (selectedThreadId.value) await selectThread(selectedThreadId.value)
}

async function selectThread(threadId: string) {
  const revision = ++selectionRevision
  const sessionId = selectedSessionId.value
  selectedThreadId.value = threadId
  selectedTurn.value = null
  turns.value = []
  checkpoints.value = []
  runs.value = []
  steps.value = []
  interactions.value = []
  progress.value = null
  const [turnPage, checkpointItems] = await Promise.all([
    listDurableTurns(sessionId, threadId, undefined, 100),
    listDurableCheckpoints(sessionId, threadId),
  ])
  if (
    revision !== selectionRevision ||
    selectedSessionId.value !== sessionId ||
    selectedThreadId.value !== threadId
  ) return
  turns.value = turnPage.items
  checkpoints.value = checkpointItems
  selectedTurn.value = turns.value[0] ?? null
  if (selectedTurn.value) await selectTurn(selectedTurn.value)
}

async function selectTurn(turn: DurableTurnView) {
  const revision = ++selectionRevision
  const sessionId = selectedSessionId.value
  const threadId = selectedThreadId.value
  const turnId = turn.turnId
  const stillCurrent = () =>
    revision === selectionRevision &&
    selectedSessionId.value === sessionId &&
    selectedThreadId.value === threadId
  runs.value = []
  steps.value = []
  interactions.value = []
  progress.value = null
  const detail = await getDurableTurn(sessionId, threadId, turnId)
  if (!stillCurrent()) return
  selectedTurn.value = detail
  const [runPage, pending, turnProgress] = await Promise.all([
    listDurableRuns(sessionId, threadId, turnId),
    listDurableInteractions(sessionId, threadId, turnId),
    getDurableTurnProgress(sessionId, threadId, turnId),
  ])
  if (!stillCurrent() || selectedTurn.value?.turnId !== turnId) return
  runs.value = runPage.items
  interactions.value = pending
  progress.value = turnProgress
  if (runs.value[0]) {
    await loadSteps(runs.value[0].runId, revision, sessionId, threadId, turnId)
  }
}

async function loadSteps(
  runId: string,
  expectedRevision = selectionRevision,
  sessionId = selectedSessionId.value,
  threadId = selectedThreadId.value,
  turnId = selectedTurn.value?.turnId ?? '',
) {
  if (!turnId) return
  const page = await listDurableSteps(sessionId, threadId, turnId, runId)
  if (
    expectedRevision !== selectionRevision ||
    selectedSessionId.value !== sessionId ||
    selectedThreadId.value !== threadId ||
    selectedTurn.value?.turnId !== turnId
  ) return
  steps.value = page.items
}

function onTurnChanged(row: DurableTurnView | null) {
  if (row) void selectTurn(row)
}

function onRunChanged(row: DurableRunView | null) {
  if (row) void loadSteps(row.runId)
}

async function addThread() {
  const result = await ElMessageBox.prompt('输入 Thread ID', '新建 Thread', {
    inputPattern: /^[A-Za-z0-9._-]{1,64}$/,
    inputErrorMessage: '仅支持字母、数字、点、下划线和短横线',
  }).catch(() => null)
  if (!result) return
  await createDurableThread(selectedSessionId.value, result.value)
  await selectSession(selectedSessionId.value)
}

async function closeSelectedThread() {
  await ElMessageBox.confirm('关闭 Thread？存在未完成任务时服务端会拒绝。', '提示', {
    type: 'warning',
  })
  await closeDurableThread(selectedSessionId.value, selectedThreadId.value)
  await selectSession(selectedSessionId.value)
}

async function closeSelectedSession() {
  await ElMessageBox.confirm('关闭 Session？存在未完成任务时服务端会拒绝。', '提示', {
    type: 'warning',
  })
  await closeDurableSession(selectedSessionId.value)
  await refreshAll()
}

async function cancelTurn() {
  if (!selectedTurn.value) return
  await ElMessageBox.confirm('取消当前 Turn？', '取消执行', { type: 'warning' })
  await controlWithAction('cancel', selectedTurn.value.turnId, {})
  await selectTurn(selectedTurn.value)
}

async function pauseTurn() {
  if (!selectedTurn.value) return
  await controlWithAction('pause', selectedTurn.value.turnId, {})
  await selectTurn(selectedTurn.value)
}

async function resumeTurn() {
  if (!selectedTurn.value) return
  await controlWithAction(
    'resume',
    `${selectedTurn.value.turnId}|${selectedTurn.value.revision}`,
    { expectedRevision: selectedTurn.value.revision },
  )
  await selectTurn(selectedTurn.value)
}

async function steerTurn() {
  if (!selectedTurn.value) return
  const result = await ElMessageBox.prompt('追加要求', 'Steer').catch(() => null)
  if (!result?.value.trim()) return
  await controlWithAction(
    'steer',
    `${selectedTurn.value.turnId}|${result.value.trim()}`,
    { text: result.value.trim() },
  )
  await selectTurn(selectedTurn.value)
}

async function injectTurn() {
  if (!selectedTurn.value) return
  const result = await ElMessageBox.prompt('注入内部上下文', 'Inject').catch(() => null)
  if (!result?.value.trim()) return
  await controlWithAction(
    'inject',
    `${selectedTurn.value.turnId}|${result.value.trim()}`,
    { text: result.value.trim() },
  )
  await selectTurn(selectedTurn.value)
}

async function withdrawSignal() {
  if (!selectedTurn.value) return
  const result = await ElMessageBox.prompt('Signal ID', '撤回信号').catch(() => null)
  if (!result?.value.trim()) return
  await controlWithAction(
    'withdraw',
    `${selectedTurn.value.turnId}|${result.value.trim()}`,
    { signalId: result.value.trim() },
  )
  await selectTurn(selectedTurn.value)
}

async function respondInteraction(item: DurableInteraction, approved: boolean) {
  if (!selectedTurn.value) return
  await controlWithAction(
    'respond',
    `${selectedTurn.value.turnId}|${item.id}|${approved}`,
    { interactionId: item.id, approved },
  )
  await selectTurn(selectedTurn.value)
}

async function respondTool(item: DurableInteraction) {
  if (!selectedTurn.value) return
  const result = await ElMessageBox.prompt('输入人工工具执行结果', '提交工具结果').catch(
    () => null,
  )
  if (!result) return
  const error = result.value.trim().startsWith('ERROR:')
  const text = error ? result.value.trim().slice(6).trim() : result.value.trim()
  const turnId = selectedTurn.value.turnId
  const fingerprint = `${turnId}|${item.id}|${error}|${text}`
  const requestId = beginDurableAction(
    selectedSessionId.value,
    'tool',
    fingerprint,
  )
  try {
    await handleActionRetry(() =>
      respondDurableTool(
        selectedSessionId.value,
        selectedThreadId.value,
        turnId,
        item.id,
        requestId,
        error,
        text,
      ),
    )
    completeDurableAction(selectedSessionId.value, 'tool', fingerprint, requestId)
    await selectTurn(selectedTurn.value)
  } catch (errorValue) {
    ElMessage.error(errorValue instanceof Error ? errorValue.message : '工具结果提交失败')
  }
}

async function sendSignal() {
  if (!selectedTurn.value) return
  const keyResult = await ElMessageBox.prompt('Signal key', '发送信号').catch(() => null)
  if (!keyResult?.value.trim()) return
  const valueResult = await ElMessageBox.prompt('JSON 值；不是合法 JSON 时按字符串发送', 'Signal 值', {
    inputValue: '{}',
  }).catch(() => null)
  if (!valueResult) return
  let value: unknown = valueResult.value
  try {
    value = JSON.parse(valueResult.value)
  } catch {
    // 保留字符串
  }
  const turnId = selectedTurn.value.turnId
  const key = keyResult.value.trim()
  const fingerprint = `${turnId}|${key}|${valueResult.value}`
  const requestId = beginDurableAction(
    selectedSessionId.value,
    'signal',
    fingerprint,
  )
  try {
    await handleActionRetry(() =>
      signalDurableTurn(
        selectedSessionId.value,
        selectedThreadId.value,
        turnId,
        requestId,
        key,
        value,
      ),
    )
    completeDurableAction(selectedSessionId.value, 'signal', fingerprint, requestId)
    ElMessage.success('信号已提交')
    await selectTurn(selectedTurn.value)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '信号提交失败')
  }
}

async function controlWithAction(
  action: 'cancel' | 'pause' | 'resume' | 'steer' | 'inject' | 'withdraw' | 'respond',
  fingerprint: string,
  body: Record<string, unknown>,
) {
  if (!selectedTurn.value) return
  const requestId = beginDurableAction(
    selectedSessionId.value,
    action,
    fingerprint,
  )
  try {
    await handleActionRetry(() =>
      controlDurableTurn(
        selectedSessionId.value,
        selectedThreadId.value,
        selectedTurn.value!.turnId,
        action,
        body,
        requestId,
      ),
    )
    completeDurableAction(selectedSessionId.value, action, fingerprint, requestId)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : 'Durable 控制失败')
  }
}

async function handleActionRetry<T>(action: () => Promise<T>): Promise<T> {
  try {
    return await action()
  } catch (firstError) {
    await new Promise((resolve) => window.setTimeout(resolve, 500))
    try {
      return await action()
    } catch {
      throw firstError
    }
  }
}

async function loadEvents() {
  jsonValue.value = await listDurableEvents(selectedSessionId.value, {
    threadId: selectedThreadId.value || undefined,
    turnId: selectedTurn.value?.turnId,
    limit: 100,
  })
  jsonVisible.value = true
}

async function restoreCheckpoint(item: DurableCheckpoint) {
  const expected = await ElMessageBox.prompt('目标 Thread 当前 position', '恢复检查点', {
    inputValue: '0',
  }).catch(() => null)
  if (!expected) return
  await restoreDurableCheckpoint(selectedSessionId.value, selectedThreadId.value, {
    position: Number(item.position),
    expectedPosition: Number(expected.value),
  })
  ElMessage.success('检查点已提交恢复')
  await selectThread(selectedThreadId.value)
}

async function forkThread(item: DurableCheckpoint) {
  const target = await ElMessageBox.prompt('目标 Thread ID', 'Fork Thread').catch(() => null)
  if (!target?.value.trim()) return
  await forkDurableThread(selectedSessionId.value, selectedThreadId.value, {
    position: Number(item.position),
    targetThreadId: target.value.trim(),
  })
  await selectSession(selectedSessionId.value)
}

async function forkSession(item: DurableCheckpoint) {
  const target = await ElMessageBox.prompt('目标 Session ID', 'Fork Session').catch(() => null)
  if (!target?.value.trim()) return
  await forkDurableSession(selectedSessionId.value, selectedThreadId.value, {
    position: Number(item.position),
    targetSessionId: target.value.trim(),
  })
  await refreshAll()
}

function duration(start?: number, end?: number) {
  if (!start) return '-'
  const value = Math.max(0, (end || Date.now()) - start)
  return value < 1000 ? `${value} ms` : `${(value / 1000).toFixed(1)} s`
}

function turnTag(status: string) {
  if (status === 'SUCCEEDED') return 'success'
  if (status === 'FAILED' || status === 'CANCELLED') return 'danger'
  if (status === 'RUNNING' || status === 'WAITING') return 'warning'
  return 'info'
}

function compactJson(value: unknown) {
  if (value == null) return '-'
  return typeof value === 'string' ? value : JSON.stringify(value)
}

function prettyJson(value: unknown) {
  return JSON.stringify(value, null, 2)
}

async function refreshSelectedTurn() {
  if (!selectedTurn.value || !selectedSessionId.value || !selectedThreadId.value) return
  const status = selectedTurn.value.status
  if (
    status === 'SUCCEEDED' ||
    status === 'FAILED' ||
    status === 'CANCELLED' ||
    status === 'CONVERTED'
  ) {
    return
  }
  const revision = selectionRevision
  const sessionId = selectedSessionId.value
  const threadId = selectedThreadId.value
  const turnId = selectedTurn.value.turnId
  const stillCurrent = () =>
    revision === selectionRevision &&
    selectedSessionId.value === sessionId &&
    selectedThreadId.value === threadId &&
    selectedTurn.value?.turnId === turnId
  try {
    const turn = await getDurableTurn(sessionId, threadId, turnId)
    if (!stillCurrent()) return
    selectedTurn.value = turn
    const pending = await listDurableInteractions(sessionId, threadId, turnId)
    if (!stillCurrent()) return
    interactions.value = pending
    const turnProgress = await getDurableTurnProgress(sessionId, threadId, turnId)
    if (!stillCurrent()) return
    progress.value = turnProgress
  } catch {
    // 断开或终态后停止更新，下一次手动刷新会重新同步。
  }
}

onMounted(async () => {
  await refreshAll()
  refreshTimer = window.setInterval(() => void refreshSelectedTurn(), 2500)
})

onBeforeUnmount(() => {
  window.clearInterval(refreshTimer)
})
</script>

<style scoped>
.durable-page {
  gap: 14px;
}

.durable-page .stats {
  grid-template-columns: repeat(4, minmax(0, 1fr));
}

.durable-layout {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: 14px;
  align-items: start;
}

.detail-column {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}

.session-panel {
  position: sticky;
  top: 0;
}

.panel-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
  font-weight: 600;
}

.panel-actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.session-list,
.thread-list,
.checkpoint-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.session-item,
.thread-item {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 8px 9px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: #fff;
  color: var(--text-1);
  text-align: left;
  cursor: pointer;
}

.session-item {
  flex-direction: column;
  align-items: flex-start;
}

.session-item.active,
.thread-item.active {
  border-color: var(--brand);
  background: var(--brand-pill);
}

.session-id {
  width: 100%;
  overflow: hidden;
  font-family: var(--hg-mono);
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.session-meta,
.muted {
  color: var(--text-3);
  font-size: 11px;
}

.thread-list {
  flex-direction: row;
  flex-wrap: wrap;
}

.thread-item {
  width: auto;
}

.turn-summary {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
  margin-bottom: 12px;
}

.turn-summary > div {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 9px 10px;
  border: 1px solid var(--line-soft);
  border-radius: 8px;
  background: var(--bg-page);
}

.turn-summary span {
  color: var(--text-3);
  font-size: 11px;
}

.interaction-box {
  margin: 12px 0;
  padding: 10px;
  border: 1px solid rgba(245, 158, 11, 0.28);
  border-radius: 9px;
  background: rgba(245, 158, 11, 0.06);
}

.sub-title {
  margin: 12px 0 8px;
  color: var(--text-2);
  font-size: 12px;
  font-weight: 600;
}

.interaction-item,
.checkpoint-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 7px 0;
  border-top: 1px solid var(--line-soft);
}

.json-view {
  max-height: 70vh;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 11px;
}

@media (max-width: 1100px) {
  .durable-layout {
    grid-template-columns: 1fr;
  }

  .session-panel {
    position: static;
  }
}
</style>
