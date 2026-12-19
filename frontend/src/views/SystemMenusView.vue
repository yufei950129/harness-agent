<template>
  <div class="hg-view system-page">
    <header class="page-head">
      <div>
        <h1>菜单管理</h1>
        <p>按若依规则维护目录、菜单和按钮权限，目录与菜单支持多级嵌套</p>
      </div>
      <div class="head-actions">
        <el-button class="btn-ghost" :loading="loading" @click="load">刷新</el-button>
        <el-button
          v-if="auth.hasPermi('system:menu:add')"
          type="primary"
          @click="openCreate()"
        >
          新增菜单
        </el-button>
      </div>
    </header>

    <section class="stats">
      <div class="stat">
        <div class="stat-label">菜单节点</div>
        <div class="stat-value">{{ menus.length }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">目录 / 菜单</div>
        <div class="stat-value primary">{{ directoryCount }} / {{ pageCount }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">按钮权限</div>
        <div class="stat-value">{{ buttonCount }}</div>
      </div>
    </section>

    <section class="card">
      <div class="card-head">
        <div class="card-title">菜单结构</div>
        <div class="card-note">类型 M 目录、C 菜单、F 按钮</div>
      </div>
      <el-table
        class="menu-table"
        v-loading="loading"
        :data="menuTree"
        row-key="id"
        default-expand-all
        :tree-props="{ children: 'children' }"
      >
        <el-table-column type="index" label="序号" width="64" align="center" :index="rowIndex" />
        <el-table-column prop="menuName" label="菜单名称" min-width="210" />
        <el-table-column label="类型" width="80">
          <template #default="{ row }">
            <el-tag :type="menuTypeTag(row.menuType)" size="small">
              {{ menuTypeLabel(row.menuType) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="path" label="路由地址" min-width="150" show-overflow-tooltip />
        <el-table-column prop="perms" label="权限标识" min-width="170" show-overflow-tooltip />
        <el-table-column prop="orderNum" label="排序" width="75" align="center" />
        <el-table-column label="显示" width="80">
          <template #default="{ row }">{{ row.visible === '0' ? '显示' : '隐藏' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="85">
          <template #default="{ row }">
            <el-tag :type="row.status === '0' ? 'success' : 'info'" size="small">
              {{ row.status === '0' ? '正常' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="auth.hasPermi('system:menu:add')"
              link
              type="primary"
              size="small"
              @click="openCreate(row.id)"
            >
              新增下级
            </el-button>
            <el-button
              v-if="auth.hasPermi('system:menu:edit')"
              link
              type="primary"
              size="small"
              @click="openEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-if="auth.hasPermi('system:menu:remove')"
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
    </section>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑菜单' : '新增菜单'" width="580px">
      <el-form label-width="90px">
        <el-form-item label="上级菜单">
          <el-tree-select
            v-model="form.parentId"
            :data="menuOptions"
            check-strictly
            default-expand-all
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="菜单类型">
          <el-radio-group v-model="form.menuType">
            <el-radio value="M">目录</el-radio>
            <el-radio value="C">菜单</el-radio>
            <el-radio value="F">按钮</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="菜单名称" required>
          <el-input v-model="form.menuName" maxlength="64" />
        </el-form-item>
        <el-form-item label="显示顺序">
          <el-input-number v-model="form.orderNum" :min="0" :max="9999" style="width: 100%" />
        </el-form-item>
        <el-form-item v-if="form.menuType !== 'F'" label="路由地址">
          <el-input v-model="form.path" placeholder="/system/menus" />
        </el-form-item>
        <el-form-item v-if="form.menuType === 'C'" label="组件路径">
          <el-input v-model="form.component" placeholder="system/menus/index" />
        </el-form-item>
        <el-form-item label="权限标识">
          <el-input v-model="form.perms" placeholder="system:menu:list" />
        </el-form-item>
        <el-form-item label="菜单图标">
          <el-input v-model="form.icon" placeholder="可选，例如 system" />
        </el-form-item>
        <el-form-item v-if="form.menuType !== 'F'" label="可见状态">
          <el-radio-group v-model="form.visible">
            <el-radio value="0">显示</el-radio>
            <el-radio value="1">隐藏</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="菜单状态">
          <el-radio-group v-model="form.status">
            <el-radio value="0">正常</el-radio>
            <el-radio value="1">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button
          v-if="editingId ? auth.hasPermi('system:menu:edit') : auth.hasPermi('system:menu:add')"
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
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import {
  createSystemMenu,
  deleteSystemMenu,
  listSystemMenus,
  updateSystemMenu,
  type SystemMenu,
  type SystemMenuInput,
} from '@/api/system'
import { buildTree, type TreeNode } from '@/utils/tree'

const auth = useAuthStore()
const menus = ref<SystemMenu[]>([])
const loading = ref(false)
const saving = ref(false)
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const blankForm = (): SystemMenuInput => ({
  parentId: 0,
  menuName: '',
  orderNum: 0,
  path: '',
  component: '',
  menuType: 'C',
  visible: '0',
  status: '0',
  perms: '',
  icon: '',
})

const form = reactive<SystemMenuInput>(blankForm())
const menuTree = computed<TreeNode<SystemMenu>[]>(() => buildTree(menus.value))
const directoryCount = computed(() => menus.value.filter((item) => item.menuType === 'M').length)
const pageCount = computed(() => menus.value.filter((item) => item.menuType === 'C').length)
const buttonCount = computed(() => menus.value.filter((item) => item.menuType === 'F').length)
const menuOptions = computed(() => {
  const map = (items: TreeNode<SystemMenu>[]): Array<Record<string, unknown>> =>
    items
      .filter((item) => item.menuType !== 'F')
      .map((item) => ({
        value: item.id,
        label: `${item.menuName} (${item.id})`,
        children: item.children?.length ? map(item.children) : undefined,
      }))
  return [{ value: 0, label: '主目录', children: map(menuTree.value) }]
})

function menuTypeLabel(type: string) {
  return type === 'M' ? '目录' : type === 'F' ? '按钮' : '菜单'
}

function menuTypeTag(type: string) {
  return type === 'M' ? 'warning' : type === 'F' ? 'info' : 'success'
}

function rowIndex(index: number) {
  return index + 1
}

async function load() {
  loading.value = true
  try {
    menus.value = await listSystemMenus()
  } finally {
    loading.value = false
  }
}

function openCreate(parentId = 0) {
  editingId.value = null
  Object.assign(form, blankForm(), { parentId })
  dialogVisible.value = true
}

function openEdit(row: SystemMenu) {
  editingId.value = row.id
  Object.assign(form, {
    parentId: row.parentId,
    menuName: row.menuName,
    orderNum: row.orderNum,
    path: row.path,
    component: row.component,
    menuType: row.menuType,
    visible: row.visible,
    status: row.status,
    perms: row.perms,
    icon: row.icon,
  })
  dialogVisible.value = true
}

async function submit() {
  if (!form.menuName.trim()) {
    ElMessage.warning('请填写菜单名称')
    return
  }
  saving.value = true
  try {
    if (editingId.value) await updateSystemMenu(editingId.value, { ...form })
    else await createSystemMenu({ ...form })
    ElMessage.success(editingId.value ? '菜单已更新' : '菜单已创建')
    dialogVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function remove(row: SystemMenu) {
  try {
    await ElMessageBox.confirm(`删除菜单「${row.menuName}」？请先确认没有下级节点。`, '提示', {
      type: 'warning',
    })
  } catch {
    return
  }
  await deleteSystemMenu(row.id)
  ElMessage.success('菜单已删除')
  await load()
}

onMounted(load)
</script>

<style scoped>
.system-page .stats {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.menu-table :deep(.el-table__row) {
  height: 32px;
}

.menu-table :deep(.el-table__cell) {
  padding: 0 !important;
}

.menu-table :deep(.cell) {
  padding: 0 9px;
  line-height: 16px;
}

.menu-table :deep(.el-tag) {
  height: 20px;
  padding: 0 5px;
  font-size: 11px;
  line-height: 18px;
}

.menu-table :deep(.el-button.is-link) {
  height: 16px;
  min-height: 0;
  padding: 0 3px;
  font-size: 11px;
  line-height: 16px;
}

.menu-table :deep(.el-button.is-link + .el-button.is-link) {
  margin-left: 4px;
}

.menu-table :deep(.el-table__expand-icon) {
  width: 16px;
  height: 16px;
  margin-right: 2px;
}
</style>
