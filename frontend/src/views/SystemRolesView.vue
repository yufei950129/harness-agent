<template>
  <div class="hg-view system-page">
    <header class="page-head">
      <div>
        <h1>系统角色</h1>
        <p>按若依数据权限模型配置角色、数据范围和可访问菜单</p>
      </div>
      <div class="head-actions">
        <el-button class="btn-ghost" :loading="loading" @click="load">刷新</el-button>
        <el-button
          v-if="auth.hasPermi('system:role:add')"
          type="primary"
          @click="openCreate"
        >
          新增角色
        </el-button>
      </div>
    </header>

    <section class="stats">
      <div class="stat">
        <div class="stat-label">角色总数</div>
        <div class="stat-value">{{ roles.length }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">正常角色</div>
        <div class="stat-value primary">{{ normalCount }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">停用角色</div>
        <div class="stat-value">{{ roles.length - normalCount }}</div>
      </div>
    </section>

    <section class="card">
      <div class="card-head">
        <div class="card-title">角色列表</div>
        <div class="card-note">角色权限字符用于程序鉴权</div>
      </div>
      <el-table v-loading="loading" :data="pagedRoles">
        <el-table-column type="index" label="序号" width="64" align="center" :index="rowIndex" />
        <el-table-column prop="roleName" label="角色名称" min-width="130" />
        <el-table-column prop="roleKey" label="权限字符" min-width="130">
          <template #default="{ row }">
            <span class="role-key">{{ row.roleKey }}</span>
          </template>
        </el-table-column>
        <el-table-column prop="roleSort" label="排序" width="75" align="center" />
        <el-table-column label="数据范围" min-width="150">
          <template #default="{ row }">{{ dataScopeLabel(row.dataScope) }}</template>
        </el-table-column>
        <el-table-column label="菜单权限" width="100" align="center">
          <template #default="{ row }">{{ row.menuIds?.length || 0 }}</template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="85">
          <template #default="{ row }">
            <el-tag :type="row.status === '0' ? 'success' : 'info'" size="small">
              {{ row.status === '0' ? '正常' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="auth.hasPermi('system:role:edit')"
              link
              type="primary"
              size="small"
              @click="openEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-if="auth.hasPermi('system:role:remove')"
              link
              type="danger"
              size="small"
              :disabled="row.roleKey === 'admin'"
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
        :total="roles.length"
        :sizes="[10, 20, 50]"
      />
    </section>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑角色' : '新增角色'" width="620px">
      <el-form label-width="90px">
        <el-form-item label="角色名称" required>
          <el-input v-model="form.roleName" maxlength="64" />
        </el-form-item>
        <el-form-item label="权限字符" required>
          <el-input v-model="form.roleKey" maxlength="100" placeholder="例如：ops" />
        </el-form-item>
        <el-form-item label="显示顺序">
          <el-input-number v-model="form.roleSort" :min="0" :max="9999" style="width: 100%" />
        </el-form-item>
        <el-form-item label="数据范围">
          <el-select v-model="form.dataScope" style="width: 100%">
            <el-option label="全部数据权限" value="1" />
            <el-option label="自定义数据权限" value="2" />
            <el-option label="本部门数据权限" value="3" />
            <el-option label="本部门及以下数据权限" value="4" />
            <el-option label="仅本人数据权限" value="5" />
          </el-select>
        </el-form-item>
        <el-form-item label="菜单权限">
          <div class="permission-tree">
            <el-tree
              ref="permissionTreeRef"
              :data="permissionTree"
              node-key="id"
              show-checkbox
              default-expand-all
              check-strictly
            />
          </div>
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
          v-if="editingId ? auth.hasPermi('system:role:edit') : auth.hasPermi('system:role:add')"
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
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox, ElTree } from 'element-plus'
import ListPager from '@/components/ListPager.vue'
import { useAuthStore } from '@/stores/auth'
import {
  createSystemRole,
  deleteSystemRole,
  listSystemMenus,
  listSystemRoles,
  updateSystemRole,
  type SystemMenu,
  type SystemRole,
  type SystemRoleInput,
} from '@/api/system'
import { buildTree, type TreeNode } from '@/utils/tree'

interface PermissionNode {
  id: number
  label: string
  children?: PermissionNode[]
}

const auth = useAuthStore()
const roles = ref<SystemRole[]>([])
const menus = ref<SystemMenu[]>([])
const loading = ref(false)
const saving = ref(false)
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const permissionTreeRef = ref<InstanceType<typeof ElTree>>()
const page = ref(1)
const pageSize = ref(10)

const blankForm = (): SystemRoleInput => ({
  roleName: '',
  roleKey: '',
  roleSort: 0,
  dataScope: '1',
  status: '0',
  remark: '',
  menuIds: [],
})

const form = reactive<SystemRoleInput>(blankForm())
const normalCount = computed(() => roles.value.filter((item) => item.status === '0').length)
const pagedRoles = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return roles.value.slice(start, start + pageSize.value)
})
const permissionTree = computed<PermissionNode[]>(() => {
  const map = (items: TreeNode<SystemMenu>[]): PermissionNode[] =>
    items.map((item) => ({
      id: item.id,
      label: `${item.menuName}${item.menuType === 'F' ? ' · 按钮' : ''}`,
      children: item.children?.length ? map(item.children) : undefined,
    }))
  return map(buildTree(menus.value))
})

function dataScopeLabel(value: string) {
  return (
    {
      '1': '全部数据',
      '2': '自定义数据',
      '3': '本部门',
      '4': '本部门及以下',
      '5': '仅本人',
    }[value] ?? value
  )
}

function rowIndex(index: number) {
  return (page.value - 1) * pageSize.value + index + 1
}

async function load() {
  loading.value = true
  try {
    ;[roles.value, menus.value] = await Promise.all([listSystemRoles(), listSystemMenus()])
  } finally {
    loading.value = false
  }
}

async function openCreate() {
  editingId.value = null
  Object.assign(form, blankForm())
  dialogVisible.value = true
  await nextTick()
  permissionTreeRef.value?.setCheckedKeys([])
}

async function openEdit(row: SystemRole) {
  editingId.value = row.id
  Object.assign(form, {
    roleName: row.roleName,
    roleKey: row.roleKey,
    roleSort: row.roleSort,
    dataScope: row.dataScope,
    status: row.status,
    remark: row.remark,
    menuIds: [...(row.menuIds ?? [])],
  })
  dialogVisible.value = true
  await nextTick()
  permissionTreeRef.value?.setCheckedKeys(row.menuIds ?? [])
}

async function submit() {
  if (!form.roleName.trim() || !form.roleKey.trim()) {
    ElMessage.warning('请填写角色名称和权限字符')
    return
  }
  const checked = (permissionTreeRef.value?.getCheckedKeys(false) ?? []) as number[]
  const halfChecked = (permissionTreeRef.value?.getHalfCheckedKeys() ?? []) as number[]
  const input = { ...form, menuIds: [...new Set([...checked, ...halfChecked])] }
  saving.value = true
  try {
    if (editingId.value) await updateSystemRole(editingId.value, input)
    else await createSystemRole(input)
    ElMessage.success(editingId.value ? '角色已更新' : '角色已创建')
    dialogVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function remove(row: SystemRole) {
  try {
    await ElMessageBox.confirm(`删除角色「${row.roleName}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteSystemRole(row.id)
  ElMessage.success('角色已删除')
  await load()
}

onMounted(load)

watch(
  () => roles.value.length,
  (total) => {
    page.value = Math.min(page.value, Math.max(1, Math.ceil(total / pageSize.value)))
  },
)
</script>

<style scoped>
.system-page .stats {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.role-key {
  font-family: var(--hg-mono);
  color: var(--brand);
  font-size: 12px;
}

.permission-tree {
  width: 100%;
  max-height: 260px;
  overflow: auto;
  padding: 8px 10px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: #fff;
}
</style>
