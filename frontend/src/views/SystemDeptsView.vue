<template>
  <div class="hg-view system-page">
    <header class="page-head">
      <div>
        <h1>部门关系</h1>
        <p>维护若依式组织架构，部门支持多级关系和负责人信息</p>
      </div>
      <div class="head-actions">
        <el-button class="btn-ghost" :loading="loading" @click="load">刷新</el-button>
        <el-button
          v-if="auth.hasPermi('system:dept:add')"
          type="primary"
          @click="openCreate()"
        >
          新增部门
        </el-button>
      </div>
    </header>

    <section class="stats">
      <div class="stat">
        <div class="stat-label">部门总数</div>
        <div class="stat-value">{{ depts.length }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">正常部门</div>
        <div class="stat-value primary">{{ normalCount }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">停用部门</div>
        <div class="stat-value">{{ depts.length - normalCount }}</div>
      </div>
    </section>

    <section class="card">
      <div class="card-head">
        <div class="card-title">组织架构</div>
        <div class="card-note">先新增上级，再添加上级下的子部门</div>
      </div>
      <el-table
        v-loading="loading"
        :data="pagedDeptTree"
        row-key="id"
        default-expand-all
        :tree-props="{ children: 'children' }"
      >
        <el-table-column type="index" label="序号" width="64" align="center" :index="rowIndex" />
        <el-table-column prop="deptName" label="部门名称" min-width="220" />
        <el-table-column prop="leader" label="负责人" width="120" />
        <el-table-column prop="phone" label="联系电话" width="150" />
        <el-table-column prop="email" label="邮箱" min-width="180" show-overflow-tooltip />
        <el-table-column prop="orderNum" label="排序" width="80" align="center" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === '0' ? 'success' : 'info'" size="small">
              {{ row.status === '0' ? '正常' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="auth.hasPermi('system:dept:add')"
              link
              type="primary"
              size="small"
              @click="openCreate(row.id)"
            >
              新增下级
            </el-button>
            <el-button
              v-if="auth.hasPermi('system:dept:edit')"
              link
              type="primary"
              size="small"
              @click="openEdit(row)"
            >
              编辑
            </el-button>
            <el-button
              v-if="auth.hasPermi('system:dept:remove')"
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
        :total="deptTree.length"
        :sizes="[5, 10, 20]"
      />
    </section>

    <el-dialog v-model="dialogVisible" :title="editingId ? '编辑部门' : '新增部门'" width="520px">
      <el-form label-width="90px">
        <el-form-item label="上级部门">
          <el-tree-select
            v-model="form.parentId"
            :data="deptOptions"
            check-strictly
            default-expand-all
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="部门名称" required>
          <el-input v-model="form.deptName" maxlength="64" placeholder="例如：研发部" />
        </el-form-item>
        <el-form-item label="显示顺序">
          <el-input-number v-model="form.orderNum" :min="0" :max="9999" style="width: 100%" />
        </el-form-item>
        <el-form-item label="负责人">
          <el-input v-model="form.leader" maxlength="64" />
        </el-form-item>
        <el-form-item label="联系电话">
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
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button
          v-if="editingId ? auth.hasPermi('system:dept:edit') : auth.hasPermi('system:dept:add')"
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
  createSystemDept,
  deleteSystemDept,
  listSystemDepts,
  updateSystemDept,
  type SystemDept,
  type SystemDeptInput,
} from '@/api/system'
import { buildTree, flattenTree, type TreeNode } from '@/utils/tree'

const auth = useAuthStore()
const depts = ref<SystemDept[]>([])
const loading = ref(false)
const saving = ref(false)
const dialogVisible = ref(false)
const editingId = ref<number | null>(null)
const page = ref(1)
const pageSize = ref(5)

const blankForm = (): SystemDeptInput => ({
  parentId: 0,
  deptName: '',
  orderNum: 0,
  leader: '',
  phone: '',
  email: '',
  status: '0',
})

const form = reactive<SystemDeptInput>(blankForm())
const deptTree = computed<TreeNode<SystemDept>[]>(() => buildTree(depts.value))
const pagedDeptTree = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return deptTree.value.slice(start, start + pageSize.value)
})
const deptRowOffset = computed(() =>
  flattenTree(deptTree.value.slice(0, (page.value - 1) * pageSize.value)).length,
)
const normalCount = computed(() => depts.value.filter((item) => item.status === '0').length)
const deptOptions = computed(() => {
  const map = (items: TreeNode<SystemDept>[]): Array<Record<string, unknown>> =>
    items.map((item) => ({
      value: item.id,
      label: item.deptName,
      children: item.children?.length ? map(item.children) : undefined,
    }))
  return [{ value: 0, label: '顶级部门', children: map(deptTree.value) }]
})

function rowIndex(index: number) {
  return deptRowOffset.value + index + 1
}

async function load() {
  loading.value = true
  try {
    depts.value = await listSystemDepts()
  } finally {
    loading.value = false
  }
}

function openCreate(parentId = 0) {
  editingId.value = null
  Object.assign(form, blankForm(), { parentId })
  dialogVisible.value = true
}

function openEdit(row: SystemDept) {
  editingId.value = row.id
  Object.assign(form, {
    parentId: row.parentId,
    deptName: row.deptName,
    orderNum: row.orderNum,
    leader: row.leader,
    phone: row.phone,
    email: row.email,
    status: row.status,
  })
  dialogVisible.value = true
}

async function submit() {
  if (!form.deptName.trim()) {
    ElMessage.warning('请填写部门名称')
    return
  }
  saving.value = true
  try {
    if (editingId.value) await updateSystemDept(editingId.value, { ...form })
    else await createSystemDept({ ...form })
    ElMessage.success(editingId.value ? '部门已更新' : '部门已创建')
    dialogVisible.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function remove(row: SystemDept) {
  try {
    await ElMessageBox.confirm(`删除部门「${row.deptName}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteSystemDept(row.id)
  ElMessage.success('部门已删除')
  await load()
}

onMounted(load)

watch(
  () => deptTree.value.length,
  (total) => {
    page.value = Math.min(page.value, Math.max(1, Math.ceil(total / pageSize.value)))
  },
)
</script>

<style scoped>
.system-page .stats {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}
</style>
