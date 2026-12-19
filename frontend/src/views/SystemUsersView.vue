<template>
  <div class="hg-view system-page">
    <header class="page-head">
      <div>
        <h1>系统用户</h1>
        <p>管理现有登录账号的部门、角色、状态和联系方式</p>
      </div>
      <div class="head-actions">
        <el-button class="btn-ghost" :loading="loading" @click="load">刷新</el-button>
        <el-button
          v-if="auth.hasPermi('system:user:add')"
          type="primary"
          @click="openCreate"
        >
          新增用户
        </el-button>
      </div>
    </header>

    <section class="stats">
      <div class="stat">
        <div class="stat-label">用户总数</div>
        <div class="stat-value">{{ users.length }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">正常账号</div>
        <div class="stat-value primary">{{ normalCount }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">停用账号</div>
        <div class="stat-value">{{ users.length - normalCount }}</div>
      </div>
    </section>

    <section class="card">
      <div class="card-head">
        <div class="card-title">账号列表</div>
        <div class="card-note">停用后该账号将无法登录</div>
      </div>
      <el-table v-loading="loading" :data="pagedUsers">
        <el-table-column type="index" label="序号" width="64" align="center" :index="rowIndex" />
        <el-table-column prop="username" label="用户名" min-width="130">
          <template #default="{ row }">{{ row.username }}</template>
        </el-table-column>
        <el-table-column prop="nickname" label="昵称" min-width="110" />
        <el-table-column prop="deptName" label="部门" min-width="120">
          <template #default="{ row }">{{ row.deptName || '未分配' }}</template>
        </el-table-column>
        <el-table-column label="角色" min-width="180">
          <template #default="{ row }">
            <div class="role-tags">
              <el-tag v-for="name in row.roleNames" :key="name" size="small">{{ name }}</el-tag>
              <span v-if="!row.roleNames?.length" class="muted">未分配</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="phone" label="手机" width="130" />
        <el-table-column prop="email" label="邮箱" min-width="170" show-overflow-tooltip />
        <el-table-column label="状态" width="85">
          <template #default="{ row }">
            <el-tag :type="row.status === '0' ? 'success' : 'danger'" size="small">
              {{ row.status === '0' ? '正常' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="170">
          <template #default="{ row }">{{ formatDate(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="auth.hasPermi('system:user:edit')"
              link
              type="primary"
              size="small"
              @click="openEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-if="auth.hasPermi('system:user:resetPwd')"
              link
              type="primary"
              size="small"
              @click="resetPassword(row)"
            >
              重置密码
            </el-button>
            <el-button
              v-if="auth.hasPermi('system:user:remove')"
              link
              type="danger"
              size="small"
              @click="remove(row)"
            >
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <ListPager
        v-model:page="page"
        v-model:limit="pageSize"
        :total="users.length"
        :sizes="[10, 20, 50]"
      />
    </section>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑用户' : '新增用户'" width="580px">
      <el-form label-width="90px">
        <el-form-item label="用户名" required>
          <el-input v-model="form.username" :disabled="!!editingId" maxlength="64" />
        </el-form-item>
        <el-form-item v-if="!editingId" label="初始密码" required>
          <el-input v-model="form.password" type="password" show-password maxlength="128" />
        </el-form-item>
        <el-form-item label="昵称">
          <el-input v-model="form.nickname" maxlength="64" />
        </el-form-item>
        <el-form-item label="所属部门">
          <el-tree-select
            v-model="form.deptId"
            :data="deptOptions"
            check-strictly
            default-expand-all
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.roleIds" multiple style="width: 100%" placeholder="请选择角色">
            <el-option
              v-for="role in roles"
              :key="role.id"
              :label="role.roleName"
              :value="role.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="手机">
          <el-input v-model="form.phone" maxlength="32" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="form.email" maxlength="128" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="form.status">
            <el-radio value="0">正常</el-radio>
            <el-radio value="1">停用</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="3" maxlength="500" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button
          v-if="editingId ? auth.hasPermi('system:user:edit') : auth.hasPermi('system:user:add')"
          type="primary"
          :loading="saving"
          @click="submit"
        >
          保存
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import ListPager from '@/components/ListPager.vue'
import { useAuthStore } from '@/stores/auth'
import {
  createSystemUser,
  deleteSystemUser,
  listSystemDepts,
  listSystemRoles,
  listSystemUsers,
  resetSystemUserPassword,
  updateSystemUser,
  type SystemDept,
  type SystemRole,
  type SystemUser,
} from '@/api/system'
import { buildTree, type TreeNode } from '@/utils/tree'

interface UserForm {
  username: string
  password: string
  nickname: string
  deptId: number
  phone: string
  email: string
  status: '0' | '1'
  remark: string
  roleIds: number[]
}

const auth = useAuthStore()
const users = ref<SystemUser[]>([])
const roles = ref<SystemRole[]>([])
const depts = ref<SystemDept[]>([])
const loading = ref(false)
const saving = ref(false)
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const page = ref(1)
const pageSize = ref(10)

const blankForm = (): UserForm => ({
  username: '',
  password: '',
  nickname: '',
  deptId: 0,
  phone: '',
  email: '',
  status: '0',
  remark: '',
  roleIds: [],
})

const form = reactive<UserForm>(blankForm())
const normalCount = computed(() => users.value.filter((item) => item.status === '0').length)
const pagedUsers = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return users.value.slice(start, start + pageSize.value)
})
const deptOptions = computed(() => {
  const map = (items: TreeNode<SystemDept>[]): Array<Record<string, unknown>> =>
    items.map((item) => ({
      value: item.id,
      label: item.deptName,
      children: item.children?.length ? map(item.children) : undefined,
    }))
  return [{ value: 0, label: '未分配部门', children: map(buildTree(depts.value)) }]
})

function formatDate(value: string) {
  return value ? new Date(value).toLocaleString('zh-CN') : '-'
}

function rowIndex(index: number) {
  return (page.value - 1) * pageSize.value + index + 1
}

async function load() {
  loading.value = true
  try {
    ;[users.value, roles.value, depts.value] = await Promise.all([
      listSystemUsers(),
      listSystemRoles(),
      listSystemDepts(),
    ])
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editingId.value = null
  Object.assign(form, blankForm())
  dialogVisible.value = true
}

function openEdit(row: SystemUser) {
  editingId.value = row.id
  Object.assign(form, {
    username: row.username,
    password: '',
    nickname: row.nickname,
    deptId: row.deptId ?? 0,
    phone: row.phone || '',
    email: row.email || '',
    status: row.status,
    remark: row.remark || '',
    roleIds: [...(row.roleIds ?? [])],
  })
  dialogVisible.value = true
}

async function submit() {
  if (!form.username.trim()) {
    ElMessage.warning('请填写用户名')
    return
  }
  if (!editingId.value && !form.password) {
    ElMessage.warning('请填写初始密码')
    return
  }
  saving.value = true
  try {
    if (editingId.value) {
      await updateSystemUser(editingId.value, {
        nickname: form.nickname,
        deptId: form.deptId || null,
        phone: form.phone,
        email: form.email,
        status: form.status,
        remark: form.remark,
        roleIds: form.roleIds,
      })
    } else {
      await createSystemUser({
        username: form.username,
        password: form.password,
        nickname: form.nickname,
        deptId: form.deptId || null,
        phone: form.phone,
        email: form.email,
        status: form.status,
        remark: form.remark,
        roleIds: form.roleIds,
      })
    }
    ElMessage.success(editingId.value ? '用户已更新' : '用户已创建')
    dialogVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function resetPassword(row: SystemUser) {
  try {
    const result = await ElMessageBox.prompt(
      `为「${row.username}」设置新密码`,
      '重置密码',
      {
        inputType: 'password',
        inputPattern: /^.{6,128}$/,
        inputErrorMessage: '密码至少 6 位',
      },
    )
    await resetSystemUserPassword(row.id, result.value)
    ElMessage.success('密码已重置')
  } catch {
    // 用户取消或请求失败，拦截器已处理请求错误。
  }
}

async function remove(row: SystemUser) {
  try {
    await ElMessageBox.confirm(`删除用户「${row.username}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteSystemUser(row.id)
  ElMessage.success('用户已删除')
  await load()
}

onMounted(load)

watch(
  () => users.value.length,
  (total) => {
    page.value = Math.min(page.value, Math.max(1, Math.ceil(total / pageSize.value)))
  },
)
</script>

<style scoped>
.system-page .stats {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.role-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.muted {
  color: var(--text-3);
  font-size: 12px;
}
</style>
