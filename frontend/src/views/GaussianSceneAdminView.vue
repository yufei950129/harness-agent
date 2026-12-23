<template>
  <div class="hg-view gs-admin-page">
    <header class="page-head">
      <div>
        <h1>3D场景管理</h1>
        <p>上传并发布 3D 高斯泼溅实景资源，可绑定智能体和数字人配置用于空间讲解。</p>
      </div>
      <div class="head-actions">
        <el-button :loading="loading" @click="loadScenes">刷新</el-button>
        <el-button v-if="canGenerate" type="success" plain @click="openVideoDialog">视频生成 3D 场景</el-button>
        <el-button v-if="canCreate" type="primary" @click="openCreate">新增 3D 场景</el-button>
      </div>
    </header>

    <section v-if="canGenerate" class="section-card video-jobs-card">
      <div class="jobs-head">
        <div>
          <h2>视频生成任务</h2>
          <p>上传环绕拍摄的视频，本机串行执行抽帧、COLMAP 位姿估计与 gsplat 训练；训练期间暂停实时数字人和语音识别，完成后自动恢复。</p>
        </div>
        <el-button size="small" :loading="jobsLoading" @click="loadJobs">刷新任务</el-button>
      </div>
      <div v-if="!jobs.length" class="jobs-empty">暂无视频生成任务，上传一段场景视频即可开始。</div>
      <div v-else class="job-list">
        <article v-for="job in jobs" :key="job.id" class="job-item" :class="job.status.toLowerCase()">
          <div class="job-main">
            <div class="job-title">
              <strong>{{ job.name }}</strong>
              <el-tag size="small" :type="jobStatusType(job.status)">{{ jobStatusLabel(job.status) }}</el-tag>
            </div>
            <span>{{ job.videoFileName }} · {{ formatSize(job.videoSizeBytes) }} · {{ formatTime(job.createdAt) }}</span>
            <div class="job-progress-row">
              <el-progress
                :percentage="clampProgress(job.progress)"
                :status="job.status === 'FAILED' ? 'exception' : job.status === 'SUCCEEDED' ? 'success' : undefined"
                :stroke-width="7"
              />
              <span>{{ job.message || job.stage }}</span>
            </div>
            <el-alert v-if="job.errorMessage" type="error" :closable="false" :title="job.errorMessage" show-icon />
          </div>
          <div class="job-actions">
            <el-button v-if="job.status === 'QUEUED' || job.status === 'RUNNING'" size="small" @click="cancelJob(job)">取消</el-button>
            <el-button v-if="job.status === 'SUCCEEDED' && job.sceneId" size="small" type="primary" plain @click="viewGeneratedScene(job.sceneId)">查看场景</el-button>
          </div>
        </article>
      </div>
    </section>

    <section class="section-card">
      <div class="admin-toolbar">
        <ListSearchBar :loading="loading" @search="searchScenes" @reset="resetSearch">
          <label class="list-query-field">
            <span>场景</span>
            <el-input
              v-model="keyword"
              class="list-query-input"
              clearable
              placeholder="搜索名称、描述、格式或上传人"
              @keyup.enter="searchScenes"
            />
          </label>
        </ListSearchBar>
      </div>

      <el-table v-loading="loading" :data="scenes" empty-text="暂无 3D 高斯泼溅场景">
        <el-table-column label="场景" min-width="230">
          <template #default="{ row }">
            <div class="scene-name-cell">
              <span class="format-square">{{ row.assetFormat.slice(0, 2) }}</span>
              <div>
                <strong>{{ row.name }}</strong>
                <span>{{ row.description || '暂无描述' }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="场景资源" min-width="210">
          <template #default="{ row }">
            <div class="resource-cell">
              <div>
                <el-tag size="small" effect="plain">{{ row.assetFormat }}</el-tag>
                <span>{{ formatSize(row.assetSizeBytes) }}</span>
              </div>
              <small :title="row.assetFileName">{{ row.assetFileName }}</small>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="绑定能力" min-width="150">
          <template #default="{ row }">
            <div class="binding-cell">
              <el-tag v-if="row.agentId" size="small" effect="plain">智能体 #{{ row.agentId }}</el-tag>
              <el-tag v-if="row.digitalHumanProfileId" size="small" type="success" effect="plain">
                数字人 #{{ row.digitalHumanProfileId }}
              </el-tag>
              <span v-if="!row.agentId && !row.digitalHumanProfileId">未绑定</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="92" align="center">
          <template #default="{ row }">
            <el-tag :type="row.status === 'PUBLISHED' ? 'success' : 'info'" size="small">
              {{ row.status === 'PUBLISHED' ? '已发布' : '草稿' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最近更新" width="125">
          <template #default="{ row }">
            <span class="time-cell">{{ formatTime(row.updatedAt) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <div class="row-actions">
              <el-button link type="primary" @click="openPreview(row)">查看</el-button>
              <el-button v-if="canEdit" link type="primary" @click="openEdit(row)">编辑</el-button>
              <el-button v-if="canPublish" link :type="row.status === 'PUBLISHED' ? 'warning' : 'success'" @click="togglePublish(row)">
                {{ row.status === 'PUBLISHED' ? '撤回' : '发布' }}
              </el-button>
              <el-button v-if="canRemove" link type="danger" @click="removeScene(row)">删除</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <el-dialog
      v-model="dialogVisible"
      :title="editingId ? '编辑 3D 场景' : '新增 3D 场景'"
      width="660px"
      :close-on-click-modal="false"
      destroy-on-close
    >
      <el-form label-position="top" class="scene-form">
        <div class="form-grid">
          <el-form-item label="场景名称" required>
            <el-input v-model="form.name" maxlength="120" show-word-limit placeholder="例如：企业展厅、工厂车间" />
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number v-model="form.sortOrder" :min="0" :max="9999" controls-position="right" />
          </el-form-item>
        </div>

        <el-form-item label="场景描述">
          <el-input v-model="form.description" type="textarea" :rows="2" maxlength="1000" placeholder="说明场景用途、参观重点或适用业务" />
        </el-form-item>

        <el-form-item :label="editingId ? '替换 3DGS 资源（可选）' : '3DGS 场景文件'" required>
          <div class="file-picker">
            <input
              ref="fileInputRef"
              class="hidden-file-input"
              type="file"
              accept=".ply,.spz,.splat,.ksplat"
              @change="onFilePicked"
            />
            <el-button :disabled="!!editingId && !canUpload" @click="fileInputRef?.click()">
              {{ form.file ? '重新选择' : '选择 3DGS 文件' }}
            </el-button>
            <div v-if="form.file" class="picked-file">
              <strong>{{ form.file.name }}</strong>
              <span>{{ formatSize(form.file.size) }}</span>
            </div>
            <span v-else class="file-hint">支持 PLY、SPZ、SPLAT、KSPLAT，单文件最大 300 MB</span>
          </div>
        </el-form-item>

        <div class="form-grid three">
          <el-form-item label="绑定智能体 ID">
            <el-input-number v-model="form.agentId" :min="1" controls-position="right" placeholder="可选" />
          </el-form-item>
          <el-form-item label="绑定数字人配置 ID">
            <el-input-number v-model="form.digitalHumanProfileId" :min="1" controls-position="right" placeholder="可选" />
          </el-form-item>
          <el-form-item label="场景状态">
            <el-switch v-model="form.enabled" active-text="启用" inactive-text="停用" />
          </el-form-item>
        </div>

        <el-form-item label="相机配置（JSON，可选）">
          <el-input
            v-model="form.cameraConfig"
            type="textarea"
            :rows="2"
            placeholder='留空自动适配；示例：{"position":[2,1,3],"lookAt":[0,0,0]}'
          />
          <span class="form-tip">用于指定初始观察位置；大多数场景保持留空即可自动居中。</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="submitForm">
          {{ editingId ? '保存修改' : '上传并创建' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="videoDialogVisible"
      title="视频生成 3D 场景"
      width="680px"
      :close-on-click-modal="false"
      destroy-on-close
    >
      <el-alert
        class="video-guide"
        type="info"
        :closable="false"
        show-icon
        title="拍摄建议：围绕一个静态场景缓慢移动一周，保持焦距稳定，避免快速晃动、变焦、大量行人、镜子和强反光。"
      />
      <el-form label-position="top" class="scene-form">
        <div class="form-grid">
          <el-form-item label="生成场景名称" required>
            <el-input v-model="videoForm.name" maxlength="120" show-word-limit placeholder="例如：企业展厅实景" />
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number v-model="videoForm.sortOrder" :min="0" :max="9999" controls-position="right" />
          </el-form-item>
        </div>
        <el-form-item label="场景描述">
          <el-input v-model="videoForm.description" type="textarea" :rows="2" maxlength="1000" placeholder="生成后可在 3D场景管理 中继续编辑" />
        </el-form-item>
        <el-form-item label="场景视频" required>
          <div class="file-picker">
            <input
              ref="videoFileInputRef"
              class="hidden-file-input"
              type="file"
              accept=".mp4,.mov,.mkv,.webm,.m4v,video/*"
              @change="onVideoPicked"
            />
            <el-button @click="videoFileInputRef?.click()">{{ videoForm.video ? '重新选择' : '选择拍摄视频' }}</el-button>
            <div v-if="videoForm.video" class="picked-file">
              <strong>{{ videoForm.video.name }}</strong>
              <span>{{ formatSize(videoForm.video.size) }}</span>
            </div>
            <span v-else class="file-hint">支持 MP4、MOV、MKV、WEBM、M4V，最大 500 MB；建议 15–90 秒</span>
          </div>
        </el-form-item>
        <div class="form-grid three">
          <el-form-item label="绑定智能体 ID">
            <el-input-number v-model="videoForm.agentId" :min="1" controls-position="right" placeholder="可选" />
          </el-form-item>
          <el-form-item label="绑定数字人配置 ID">
            <el-input-number v-model="videoForm.digitalHumanProfileId" :min="1" controls-position="right" placeholder="可选" />
          </el-form-item>
          <el-form-item label="生成后启用">
            <el-switch v-model="videoForm.enabled" active-text="是" inactive-text="否" />
          </el-form-item>
        </div>
        <el-form-item label="相机配置（JSON，可选）">
          <el-input v-model="videoForm.cameraConfig" type="textarea" :rows="2" placeholder='留空自动适配；示例：{"position":[2,1,3],"lookAt":[0,0,0]}' />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="videoDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="generatingVideo" @click="submitVideoJob">
          {{ generatingVideo ? '正在上传视频…' : '提交生成任务' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import ListSearchBar from '@/components/ListSearchBar.vue'
import {
  createGaussianScene,
  createGaussianSceneVideoJob,
  cancelGaussianSceneJob,
  deleteGaussianScene,
  listAdminGaussianScenes,
  listGaussianSceneJobs,
  replaceGaussianSceneAsset,
  setGaussianScenePublished,
  updateGaussianScene,
  type GaussianScene,
  type GaussianSceneJob,
  type GaussianSceneInput,
} from '@/api/gaussianScene'
import { extractErrorMessage } from '@/api/request'
import { useAuthStore } from '@/stores/auth'

const MAX_FILE_BYTES = 300 * 1024 * 1024
const ALLOWED_EXTENSIONS = new Set(['ply', 'spz', 'splat', 'ksplat'])
const router = useRouter()
const auth = useAuthStore()
const scenes = ref<GaussianScene[]>([])
const jobs = ref<GaussianSceneJob[]>([])
const loading = ref(false)
const jobsLoading = ref(false)
const saving = ref(false)
const generatingVideo = ref(false)
const keyword = ref('')
const appliedKeyword = ref('')
const dialogVisible = ref(false)
const editingId = ref<string | null>(null)
const fileInputRef = ref<HTMLInputElement | null>(null)
const videoFileInputRef = ref<HTMLInputElement | null>(null)
const videoDialogVisible = ref(false)
const form = reactive({
  name: '',
  description: '',
  agentId: null as number | null,
  digitalHumanProfileId: null as number | null,
  cameraConfig: '',
  enabled: true,
  sortOrder: 0,
  file: null as File | null,
})
const videoForm = reactive({
  name: '',
  description: '',
  agentId: null as number | null,
  digitalHumanProfileId: null as number | null,
  cameraConfig: '',
  enabled: true,
  sortOrder: 0,
  video: null as File | null,
})
let requestSequence = 0
let jobRequestSequence = 0
let jobPollTimer: number | undefined
const knownSucceededJobs = new Set<string>()

const canAdd = computed(() => auth.hasPermi('system:gaussian-scene:add'))
const canUpload = computed(() => auth.hasPermi('system:gaussian-scene:asset:upload'))
const canCreate = computed(() => canAdd.value && canUpload.value)
const canEdit = computed(() => auth.hasPermi('system:gaussian-scene:edit'))
const canRemove = computed(() => auth.hasPermi('system:gaussian-scene:remove'))
const canPublish = computed(() => auth.hasPermi('system:gaussian-scene:publish'))
const canGenerate = computed(() => auth.hasPermi('system:gaussian-scene:video:generate'))

function formatSize(bytes: number) {
  if (bytes >= 1024 * 1024 * 1024) return `${(bytes / 1024 / 1024 / 1024).toFixed(2)} GB`
  if (bytes >= 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`
  return `${Math.max(0, Math.round(bytes / 1024))} KB`
}

function formatTime(value: string) {
  if (!value) return '—'
  return new Date(value).toLocaleString('zh-CN', {
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
  })
}

function resetForm() {
  form.name = ''
  form.description = ''
  form.agentId = null
  form.digitalHumanProfileId = null
  form.cameraConfig = ''
  form.enabled = true
  form.sortOrder = scenes.value.length
  form.file = null
}

function resetVideoForm() {
  videoForm.name = ''
  videoForm.description = ''
  videoForm.agentId = null
  videoForm.digitalHumanProfileId = null
  videoForm.cameraConfig = ''
  videoForm.enabled = true
  videoForm.sortOrder = scenes.value.length
  videoForm.video = null
}

async function loadScenes() {
  const sequence = ++requestSequence
  loading.value = true
  try {
    const result = await listAdminGaussianScenes(appliedKeyword.value)
    if (sequence !== requestSequence) return
    scenes.value = result || []
  } catch {
    if (sequence === requestSequence) scenes.value = []
  } finally {
    if (sequence === requestSequence) loading.value = false
  }
}

function searchScenes() {
  appliedKeyword.value = keyword.value.trim()
  void loadScenes()
}

function resetSearch() {
  keyword.value = ''
  appliedKeyword.value = ''
  void loadScenes()
}

async function loadJobs() {
  if (!canGenerate.value) return
  const sequence = ++jobRequestSequence
  jobsLoading.value = true
  try {
    const result = await listGaussianSceneJobs()
    if (sequence !== jobRequestSequence) return
    jobs.value = result || []
    let shouldRefreshScenes = false
    for (const job of jobs.value) {
      if (job.status === 'SUCCEEDED' && !knownSucceededJobs.has(job.id)) {
        knownSucceededJobs.add(job.id)
        shouldRefreshScenes = true
      }
    }
    if (shouldRefreshScenes) void loadScenes()
  } catch {
    if (sequence === jobRequestSequence) jobs.value = []
  } finally {
    if (sequence === jobRequestSequence) jobsLoading.value = false
  }
}

function startJobPolling() {
  window.clearInterval(jobPollTimer)
  if (!canGenerate.value) return
  jobPollTimer = window.setInterval(() => {
    if (jobs.value.some((job) => job.status === 'QUEUED' || job.status === 'RUNNING')) {
      void loadJobs()
    }
  }, 2500)
}

function clampProgress(value: number) {
  return Math.max(0, Math.min(100, Math.round(Number(value) || 0)))
}

function jobStatusLabel(status: string) {
  return ({ QUEUED: '排队中', RUNNING: '生成中', SUCCEEDED: '已完成', FAILED: '失败', CANCELED: '已取消' } as Record<string, string>)[status] || status
}

function jobStatusType(status: string): 'success' | 'warning' | 'danger' | 'info' {
  if (status === 'SUCCEEDED') return 'success'
  if (status === 'FAILED') return 'danger'
  if (status === 'RUNNING' || status === 'QUEUED') return 'warning'
  return 'info'
}

function openVideoDialog() {
  if (!canGenerate.value) {
    ElMessage.warning('当前账号没有视频生成 3D 场景权限')
    return
  }
  resetVideoForm()
  videoDialogVisible.value = true
}

function onVideoPicked(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0] || null
  input.value = ''
  if (!file) return
  const extension = file.name.includes('.') ? file.name.split('.').pop()!.toLowerCase() : ''
  if (!new Set(['mp4', 'mov', 'mkv', 'webm', 'm4v']).has(extension)) {
    ElMessage.warning('仅支持 MP4、MOV、MKV、WEBM、M4V 视频')
    return
  }
  if (file.size <= 0) {
    ElMessage.warning('不能上传空视频')
    return
  }
  if (file.size > 500 * 1024 * 1024) {
    ElMessage.warning('生成视频不能超过 500 MB')
    return
  }
  videoForm.video = file
}

async function submitVideoJob() {
  if (generatingVideo.value) return
  if (!videoForm.name.trim()) {
    ElMessage.warning('请输入生成场景名称')
    return
  }
  if (!videoForm.video) {
    ElMessage.warning('请选择拍摄视频')
    return
  }
  generatingVideo.value = true
  try {
    await createGaussianSceneVideoJob({
      video: videoForm.video,
      name: videoForm.name.trim(),
      description: videoForm.description.trim(),
      agentId: videoForm.agentId || null,
      digitalHumanProfileId: videoForm.digitalHumanProfileId || null,
      cameraConfig: videoForm.cameraConfig.trim(),
      enabled: videoForm.enabled,
      sortOrder: videoForm.sortOrder,
    })
    videoDialogVisible.value = false
    ElMessage.success('视频已上传，3D 场景生成任务已进入队列')
    await loadJobs()
    startJobPolling()
  } catch (caught) {
    ElMessage.error(extractErrorMessage(caught))
  } finally {
    generatingVideo.value = false
  }
}

async function cancelJob(job: GaussianSceneJob) {
  try {
    await ElMessageBox.confirm(`确定取消“${job.name}”的生成任务吗？`, '取消任务', {
      type: 'warning',
      confirmButtonText: '取消任务',
      cancelButtonText: '继续等待',
    })
    await cancelGaussianSceneJob(job.id)
    ElMessage.success('已请求取消任务')
    await loadJobs()
  } catch {
    // 取消确认框或接口错误不重复提示。
  }
}

function viewGeneratedScene(sceneId: string) {
  void router.push(`/system/gaussian-scenes/${encodeURIComponent(sceneId)}/preview`)
}

function openCreate() {
  if (!canCreate.value) {
    ElMessage.warning('当前账号缺少新增场景或上传资源权限')
    return
  }
  editingId.value = null
  resetForm()
  dialogVisible.value = true
}

function openEdit(scene: GaussianScene) {
  editingId.value = scene.id
  form.name = scene.name
  form.description = scene.description || ''
  form.agentId = scene.agentId
  form.digitalHumanProfileId = scene.digitalHumanProfileId
  form.cameraConfig = scene.cameraConfig || ''
  form.enabled = scene.enabled
  form.sortOrder = scene.sortOrder
  form.file = null
  dialogVisible.value = true
}

function onFilePicked(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0] || null
  input.value = ''
  if (!file) return
  const extension = file.name.includes('.') ? file.name.split('.').pop()!.toLowerCase() : ''
  if (!ALLOWED_EXTENSIONS.has(extension)) {
    ElMessage.warning('仅支持 PLY、SPZ、SPLAT、KSPLAT 格式')
    return
  }
  if (file.size <= 0) {
    ElMessage.warning('不能上传空文件')
    return
  }
  if (file.size > MAX_FILE_BYTES) {
    ElMessage.warning('3DGS 场景文件不能超过 300 MB')
    return
  }
  form.file = file
}

function metadataInput(): GaussianSceneInput {
  return {
    name: form.name.trim(),
    description: form.description.trim(),
    agentId: form.agentId || null,
    digitalHumanProfileId: form.digitalHumanProfileId || null,
    cameraConfig: form.cameraConfig.trim(),
    enabled: form.enabled,
    sortOrder: form.sortOrder,
  }
}

async function submitForm() {
  if (saving.value) return
  if (!form.name.trim()) {
    ElMessage.warning('请输入场景名称')
    return
  }
  if (!editingId.value && !form.file) {
    ElMessage.warning('请选择 3DGS 场景文件')
    return
  }
  if (editingId.value && form.file && !canUpload.value) {
    ElMessage.warning('当前账号没有替换 3DGS 资源的权限')
    return
  }
  saving.value = true
  try {
    if (!editingId.value && form.file) {
      await createGaussianScene({ ...metadataInput(), file: form.file })
      ElMessage.success('3D 场景已上传，当前为草稿状态')
    } else if (editingId.value) {
      await updateGaussianScene(editingId.value, metadataInput())
      if (form.file) await replaceGaussianSceneAsset(editingId.value, form.file)
      ElMessage.success(form.file ? '场景信息与 3DGS 资源已更新' : '场景信息已保存')
    }
    dialogVisible.value = false
    await loadScenes()
  } catch (caught) {
    ElMessage.error(extractErrorMessage(caught))
  } finally {
    saving.value = false
  }
}

function openPreview(scene: GaussianScene) {
  void router.push(`/system/gaussian-scenes/${encodeURIComponent(scene.id)}/preview`)
}

async function togglePublish(scene: GaussianScene) {
  const publish = scene.status !== 'PUBLISHED'
  try {
    if (publish) {
      await ElMessageBox.confirm(
        `发布“${scene.name}”后，拥有 3D 实景空间权限的用户即可查看。`,
        '发布 3D 场景',
        { type: 'info', confirmButtonText: '发布', cancelButtonText: '取消' },
      )
    }
    await setGaussianScenePublished(scene.id, publish)
    ElMessage.success(publish ? '3D 场景已发布' : '已撤回为草稿')
    await loadScenes()
  } catch {
    // 取消确认框不提示错误；接口错误由请求拦截器展示。
  }
}

async function removeScene(scene: GaussianScene) {
  try {
    await ElMessageBox.confirm(
      `删除“${scene.name}”后，MinIO 中的 3DGS 资源也会被清理，且无法恢复。`,
      '删除 3D 场景',
      { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
    )
    await deleteGaussianScene(scene.id)
    ElMessage.success('3D 场景已删除')
    await loadScenes()
  } catch {
    // 取消删除时不提示。
  }
}

onMounted(() => {
  void loadScenes()
  if (canGenerate.value) {
    void loadJobs()
    startJobPolling()
  }
})

onBeforeUnmount(() => window.clearInterval(jobPollTimer))
</script>

<style scoped>
.gs-admin-page {
  display: flex;
  min-height: 0;
  flex-direction: column;
  gap: 14px;
}

.head-actions {
  display: flex;
  gap: 8px;
}

.section-card {
  padding: 15px;
  border: 1px solid var(--line);
  border-radius: 16px;
  background: var(--bg-card);
  box-shadow: var(--hg-shadow);
}

.admin-toolbar {
  margin-bottom: 14px;
}

.video-jobs-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.jobs-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.jobs-head h2 {
  margin: 0 0 4px;
  color: var(--text-1);
  font-size: 15px;
}

.jobs-head p {
  margin: 0;
  color: var(--text-3);
  font-size: 12px;
  line-height: 1.6;
}

.jobs-empty {
  padding: 18px;
  border: 1px dashed var(--line);
  border-radius: 10px;
  color: var(--text-3);
  font-size: 12px;
  text-align: center;
}

.job-list {
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.job-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 12px 13px;
  border: 1px solid var(--line-soft);
  border-radius: 11px;
  background: var(--bg-soft);
}

.job-item.running {
  border-color: rgba(35, 140, 148, 0.38);
}

.job-item.failed {
  border-color: rgba(219, 80, 96, 0.28);
}

.job-main {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  gap: 6px;
}

.job-title {
  display: flex;
  align-items: center;
  gap: 8px;
}

.job-title strong {
  color: var(--text-1);
  font-size: 13px;
}

.job-main > span {
  color: var(--text-3);
  font-size: 11px;
}

.job-progress-row {
  display: grid;
  align-items: center;
  grid-template-columns: minmax(140px, 280px) minmax(0, 1fr);
  gap: 10px;
}

.job-progress-row > span {
  overflow: hidden;
  color: var(--text-2);
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.job-actions {
  display: flex;
  flex: none;
  align-items: center;
  gap: 6px;
}

.video-guide {
  margin-bottom: 14px;
}

.scene-name-cell,
.resource-cell {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 10px;
}

.scene-name-cell > div,
.resource-cell {
  min-width: 0;
  flex-direction: column;
  align-items: flex-start;
  gap: 3px;
}

.scene-name-cell strong,
.resource-cell small {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.scene-name-cell strong {
  color: var(--text-1);
  font-size: 13px;
}

.scene-name-cell span:not(.format-square),
.resource-cell small,
.time-cell {
  color: var(--text-3);
  font-size: 11px;
}

.format-square {
  display: grid;
  width: 38px;
  height: 38px;
  flex: none;
  place-items: center;
  border-radius: 10px;
  background: linear-gradient(145deg, #dff5f5, #c7e8ec);
  color: #176d78;
  font-size: 10px;
  font-weight: 800;
}

.resource-cell > div {
  display: flex;
  align-items: center;
  gap: 7px;
}

.resource-cell > div span {
  color: var(--text-3);
  font-size: 11px;
}

.binding-cell,
.row-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px;
}

.binding-cell > span {
  color: var(--text-3);
  font-size: 11px;
}

.form-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 150px;
  gap: 12px;
}

.form-grid.three {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.form-grid :deep(.el-input-number) {
  width: 100%;
}

.file-picker {
  display: flex;
  width: 100%;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  padding: 10px;
  border: 1px dashed var(--line);
  border-radius: 10px;
  background: var(--bg-soft);
}

.hidden-file-input {
  display: none;
}

.picked-file {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
}

.picked-file strong {
  max-width: 320px;
  overflow: hidden;
  color: var(--text-1);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.picked-file span,
.file-hint,
.form-tip {
  color: var(--text-3);
  font-size: 11px;
  line-height: 1.55;
}

.form-tip {
  display: block;
  margin-top: 4px;
}

@media (max-width: 720px) {
  .form-grid,
  .form-grid.three {
    grid-template-columns: 1fr;
  }

  .job-item,
  .jobs-head {
    align-items: stretch;
    flex-direction: column;
  }

  .job-progress-row {
    grid-template-columns: 1fr;
  }
}
</style>
