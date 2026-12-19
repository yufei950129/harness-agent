<template>
  <div class="hg-view access-codes-view">
    <header class="page-head">
      <div>
        <h1>授权码管理</h1>
        <p>生成和管理架构图查看授权码，仅管理员可以创建、启停和删除授权码</p>
      </div>
      <div v-if="canList" class="head-actions">
        <el-input
          v-model="newLabel"
          class="label-input"
          maxlength="128"
          clearable
          placeholder="备注（可选，例如：发给张三）"
          @keyup.enter="generateCode"
        />
        <el-button :loading="loading" @click="load">刷新</el-button>
        <el-button
          v-if="canAdd"
          type="primary"
          :loading="creating"
          @click="generateCode"
        >
          生成授权码
        </el-button>
      </div>
    </header>

    <el-result
      v-if="!canList"
      icon="warning"
      title="无访问权限"
      sub-title="授权码功能仅管理员可操作"
    />

    <template v-else>
      <section class="stats">
        <div class="stat">
          <div class="stat-label">授权码总数</div>
          <div class="stat-value">{{ codes.length }}</div>
        </div>
        <div class="stat">
          <div class="stat-label">启用中</div>
          <div class="stat-value primary">{{ enabledCount }}</div>
        </div>
        <div class="stat">
          <div class="stat-label">累计查看次数</div>
          <div class="stat-value">{{ totalUsed }}</div>
        </div>
      </section>

      <section class="card">
        <div class="card-head">
          <div class="card-title">架构图授权码</div>
          <div class="card-note">点击“复制”发给需要查看架构图的人；停用或删除后立即失效</div>
        </div>
        <el-table v-loading="loading" :data="codes" row-key="id" empty-text="暂无授权码">
          <el-table-column label="授权码" min-width="300">
            <template #default="{ row }">
              <span class="access-code-value">{{ row.code }}</span>
              <el-button link type="primary" size="small" @click="copyCode(row.code)">
                复制
              </el-button>
            </template>
          </el-table-column>
          <el-table-column prop="label" label="备注" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.label || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.enabled ? 'success' : 'info'" size="small">
                {{ row.enabled ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="usedCount" label="查看次数" width="90" align="center" />
          <el-table-column label="创建人" width="120">
            <template #default="{ row }">
              {{ row.createdBy || 'system' }}
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">
              {{ formatTime(row.createdAt) }}
            </template>
          </el-table-column>
          <el-table-column label="最近使用" width="170">
            <template #default="{ row }">
              {{ formatTime(row.lastUsedAt) }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="170" fixed="right">
            <template #default="{ row }">
              <el-button
                v-if="canEdit"
                link
                type="primary"
                size="small"
                :loading="busyId === row.id"
                @click="toggleEnabled(row)"
              >
                {{ row.enabled ? '停用' : '启用' }}
              </el-button>
              <el-button
                v-if="canRemove"
                link
                type="danger"
                size="small"
                :loading="busyId === row.id"
                @click="removeCode(row)"
              >
                删除
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </section>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createArchitectureAccessCode,
  deleteArchitectureAccessCode,
  listArchitectureAccessCodes,
  setArchitectureAccessCodeEnabled,
  type ArchitectureAccessCode,
} from '@/api/accessCode'
import { extractErrorMessage } from '@/api/request'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const creating = ref(false)
const busyId = ref<number | null>(null)
const newLabel = ref('')
const codes = ref<ArchitectureAccessCode[]>([])

const canList = computed(() => auth.hasPermi('system:access-code:list'))
const canAdd = computed(() => auth.hasPermi('system:access-code:add'))
const canEdit = computed(() => auth.hasPermi('system:access-code:edit'))
const canRemove = computed(() => auth.hasPermi('system:access-code:remove'))
const enabledCount = computed(() => codes.value.filter((item) => item.enabled).length)
const totalUsed = computed(() =>
  codes.value.reduce((total, item) => total + (item.usedCount || 0), 0),
)

function formatTime(value?: string | null) {
  if (!value) return '-'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN')
}

async function load() {
  if (!canList.value) return
  loading.value = true
  try {
    codes.value = await listArchitectureAccessCodes()
  } finally {
    loading.value = false
  }
}

async function generateCode() {
  if (!canAdd.value || creating.value) return
  creating.value = true
  try {
    const created = await createArchitectureAccessCode(newLabel.value.trim())
    newLabel.value = ''
    ElMessage.success('授权码已生成')
    await load()
    await copyCode(created.code, false)
  } catch (error) {
    ElMessage.error(extractErrorMessage(error))
  } finally {
    creating.value = false
  }
}

async function toggleEnabled(row: ArchitectureAccessCode) {
  if (!canEdit.value || busyId.value !== null) return
  busyId.value = row.id
  try {
    await setArchitectureAccessCodeEnabled(row.id, !row.enabled)
    ElMessage.success(row.enabled ? '授权码已停用' : '授权码已启用')
    await load()
  } catch (error) {
    ElMessage.error(extractErrorMessage(error))
  } finally {
    busyId.value = null
  }
}

async function removeCode(row: ArchitectureAccessCode) {
  if (!canRemove.value || busyId.value !== null) return
  try {
    await ElMessageBox.confirm(
      `确定删除授权码 ${row.code} 吗？删除后使用该授权码将无法查看架构图。`,
      '删除授权码',
      { type: 'warning', confirmButtonText: '确定删除', cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  busyId.value = row.id
  try {
    await deleteArchitectureAccessCode(row.id)
    ElMessage.success('授权码已删除')
    await load()
  } catch (error) {
    ElMessage.error(extractErrorMessage(error))
  } finally {
    busyId.value = null
  }
}

async function copyCode(code: string, notify = true) {
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(code)
    } else {
      const textarea = document.createElement('textarea')
      textarea.value = code
      textarea.style.position = 'fixed'
      textarea.style.opacity = '0'
      document.body.appendChild(textarea)
      textarea.select()
      document.execCommand('copy')
      document.body.removeChild(textarea)
    }
    if (notify) ElMessage.success('授权码已复制')
  } catch {
    if (notify) ElMessage.warning('复制失败，请手动选择授权码')
  }
}

onMounted(load)
</script>

<style scoped>
.access-codes-view {
  min-height: 100%;
}

.head-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.label-input {
  width: 240px;
}

.stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 18px;
}

.stat {
  padding: 16px 18px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--bg-card);
  box-shadow: var(--hg-shadow);
}

.stat-label {
  color: var(--text-3);
  font-size: 12px;
}

.stat-value {
  margin-top: 6px;
  color: var(--text-1);
  font-size: 24px;
  font-weight: 700;
}

.stat-value.primary {
  color: var(--brand);
}

.access-code-value {
  display: inline-block;
  margin-right: 8px;
  padding: 2px 7px;
  border-radius: 5px;
  background: var(--bg-card-muted);
  color: var(--text-1);
  font-family: var(--hg-mono);
  font-size: 12.5px;
  font-weight: 600;
  letter-spacing: 0.03em;
}

@media (max-width: 720px) {
  .stats {
    grid-template-columns: 1fr;
  }

  .label-input {
    width: 100%;
  }
}
</style>
