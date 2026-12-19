<template>
  <el-dialog v-model="newChat.visible" title="新建会话" width="480px">
    <el-form label-width="76px">
      <el-form-item label="分组">
        <el-popover
          v-model:visible="groupPopoverVisible"
          placement="bottom-start"
          :width="360"
          trigger="click"
          popper-class="new-chat-group-popper"
        >
          <template #reference>
            <button class="group-picker" type="button">
              <el-icon><Folder /></el-icon>
              <span>{{ selectedGroupName }}</span>
              <el-icon class="group-picker-arrow"><ArrowDown /></el-icon>
            </button>
          </template>

          <div class="group-popover">
            <el-input
              v-model="groupQuery"
              placeholder="搜索分组"
              :prefix-icon="Search"
              clearable
            />
            <div class="group-list">
              <button
                v-for="group in visibleGroups"
                :key="group.groupId || 'default'"
                class="group-row"
                :class="{ active: selectedGroupId === group.groupId }"
                type="button"
                @click="selectGroup(group.groupId)"
              >
                <el-icon><Folder /></el-icon>
                <span>{{ group.name }}</span>
                <span v-if="!group.groupId" class="group-default-tag">默认</span>
              </button>
              <div v-if="visibleCustomGroups.length === 0" class="group-empty">
                {{ groupQuery ? '没有匹配的分组' : '暂无分组' }}
              </div>
            </div>
            <button class="create-group-row" type="button" @click="openGroupCreate">
              <el-icon><FolderAdd /></el-icon>
              <span>新建分组</span>
            </button>
          </div>
        </el-popover>
      </el-form-item>

      <el-form-item label="权限">
        <el-select v-model="permission" style="width: 100%">
          <el-option
            v-for="p in permissions"
            :key="p.id"
            :label="p.label"
            :value="p.id"
          />
        </el-select>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="newChat.close()">取消</el-button>
      <el-button type="primary" :loading="creating" @click="confirm">创建</el-button>
    </template>
  </el-dialog>

  <el-dialog
    v-model="groupCreateVisible"
    title="新建分组"
    width="380px"
    append-to-body
  >
    <el-input
      v-model="newGroupName"
      maxlength="40"
      show-word-limit
      placeholder="输入分组名称"
      @keydown.enter.prevent="submitGroup"
    />
    <template #footer>
      <el-button @click="groupCreateVisible = false">取消</el-button>
      <el-button type="primary" :loading="groupCreating" @click="submitGroup">
        创建
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowDown, Folder, FolderAdd, Search } from '@element-plus/icons-vue'
import { createSession, listPermissions, type PermissionOption } from '@/api/session'
import { createChatGroup } from '@/api/chatGroup'
import { useHarnessStore } from '@/stores/harness'
import { useNewChatStore } from '@/stores/newChat'

const router = useRouter()
const harness = useHarnessStore()
const newChat = useNewChatStore()

const permissions = ref<PermissionOption[]>([])
const permission = ref('BYPASS')
const selectedGroupId = ref('')
const groupPopoverVisible = ref(false)
const groupQuery = ref('')
const groupCreateVisible = ref(false)
const newGroupName = ref('')
const groupCreating = ref(false)
const creating = ref(false)

const selectedGroupName = computed(
  () =>
    harness.groups.find((group) => group.groupId === selectedGroupId.value)?.name ??
    '默认工作区',
)

const visibleCustomGroups = computed(() => {
  const query = groupQuery.value.trim().toLocaleLowerCase()
  if (!query) return harness.groups
  return harness.groups.filter((group) =>
    group.name.toLocaleLowerCase().includes(query),
  )
})

const visibleGroups = computed(() => {
  const query = groupQuery.value.trim().toLocaleLowerCase()
  const defaultMatches = !query || '默认工作区'.toLocaleLowerCase().includes(query)
  return [
    ...(defaultMatches
      ? [{ groupId: '', name: '默认工作区', workspaceDir: '' }]
      : []),
    ...visibleCustomGroups.value,
  ]
})

onMounted(async () => {
  permissions.value = await listPermissions()
  await harness.loadGroups()
})

watch(
  () => newChat.visible,
  async (visible) => {
    if (!visible) return
    selectedGroupId.value = ''
    groupQuery.value = ''
    groupPopoverVisible.value = false
    permission.value = 'BYPASS'
    await harness.loadGroups()
  },
)

watch(groupPopoverVisible, (visible) => {
  if (!visible) groupQuery.value = ''
})

function selectGroup(groupId: string) {
  selectedGroupId.value = groupId
  groupPopoverVisible.value = false
}

function openGroupCreate() {
  groupPopoverVisible.value = false
  newGroupName.value = ''
  groupCreateVisible.value = true
}

async function submitGroup() {
  const name = newGroupName.value.trim()
  if (!name) {
    ElMessage.warning('请输入分组名称')
    return
  }
  groupCreating.value = true
  try {
    const group = await createChatGroup(name)
    await harness.loadGroups()
    selectedGroupId.value = group.groupId
    groupCreateVisible.value = false
    ElMessage.success('分组已创建')
  } catch {
    // 拦截器已提示
  } finally {
    groupCreating.value = false
  }
}

async function confirm() {
  creating.value = true
  try {
    const res = await createSession(permission.value, selectedGroupId.value || undefined)
    newChat.close()
    await router.push({ path: '/', query: { sessionId: res.sessionId } })
    await harness.loadSessions()
  } catch {
    // 拦截器已提示
  } finally {
    creating.value = false
  }
}
</script>

<style scoped>
.group-picker {
  display: flex;
  width: 100%;
  height: 34px;
  align-items: center;
  gap: 8px;
  padding: 0 11px;
  border: 1px solid #dcdfe6;
  border-radius: 8px;
  background: #fff;
  color: var(--text-1);
  font: inherit;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
  transition:
    border-color 150ms ease,
    box-shadow 150ms ease;
}

.group-picker:hover {
  border-color: #c7cbcf;
}

.group-picker:focus-visible {
  border-color: var(--brand);
  outline: none;
  box-shadow: 0 0 0 2px rgba(15, 118, 110, 0.09);
}

.group-picker span {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.group-picker-arrow {
  margin-left: auto;
  color: var(--text-3);
}

.group-popover {
  margin: -2px;
}

.group-list {
  max-height: 190px;
  margin-top: 8px;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: rgba(31, 35, 41, 0.22) transparent;
}

.group-list::-webkit-scrollbar {
  width: 6px;
}

.group-list::-webkit-scrollbar-track {
  background: transparent;
}

.group-list::-webkit-scrollbar-thumb {
  border-radius: 3px;
  background: rgba(31, 35, 41, 0.22);
}

.group-row,
.create-group-row {
  display: flex;
  width: 100%;
  min-height: 38px;
  align-items: center;
  gap: 9px;
  padding: 0 10px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--text-1);
  font: inherit;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
}

.group-row:hover,
.group-row.active,
.create-group-row:hover {
  background: #f3f6f5;
}

.group-row span:nth-child(2) {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.group-default-tag {
  padding: 1px 6px;
  border-radius: 100px;
  background: #eef7f5;
  color: var(--brand);
  font-size: 10px;
}

.group-empty {
  padding: 20px 10px;
  color: var(--text-3);
  font-size: 12.5px;
  text-align: center;
}

.create-group-row {
  margin-top: 6px;
  border-top: 1px solid var(--line-soft);
  border-radius: 0 0 7px 7px;
  color: var(--text-1);
}

:global(.new-chat-group-popper.el-popover.el-popper) {
  padding: 10px;
  border: 1px solid var(--line);
  border-radius: 12px;
  box-shadow:
    0 14px 36px rgba(15, 20, 25, 0.13),
    0 2px 8px rgba(15, 20, 25, 0.05);
}
</style>
