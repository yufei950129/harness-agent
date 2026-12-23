<template>
  <div class="hg-view gs-detail-page">
    <header class="page-head">
      <div class="head-copy">
        <el-button link @click="goBack">← 返回{{ adminPreview ? '场景管理' : '实景空间' }}</el-button>
        <div class="title-line">
          <h1>{{ scene?.name || '3D 实景空间' }}</h1>
          <el-tag v-if="scene" size="small" effect="plain">{{ scene.assetFormat }}</el-tag>
          <el-tag v-if="adminPreview && scene" size="small" :type="scene.status === 'PUBLISHED' ? 'success' : 'info'">
            {{ scene.status === 'PUBLISHED' ? '已发布' : '草稿' }}
          </el-tag>
        </div>
        <p>{{ scene?.description || '使用鼠标旋转、缩放和移动视角，探索 3D 高斯泼溅实景。' }}</p>
      </div>
      <div class="head-actions">
        <el-button :loading="loading" @click="loadScene">刷新</el-button>
        <el-button v-if="scene" @click="viewportRef?.resetCamera()">重置视角</el-button>
        <el-button type="primary" plain @click="toggleFullscreen">
          {{ fullscreen ? '退出全屏' : '放大全屏' }}
        </el-button>
      </div>
    </header>

    <div v-if="loading && !scene" class="scene-loading hg-card">
      <span class="loading-orb" />
      <strong>正在读取 3D 场景信息…</strong>
    </div>

    <div v-else-if="loadError && !scene" class="scene-error hg-card">
      <strong>无法打开这个 3D 场景</strong>
      <span>{{ loadError }}</span>
      <el-button @click="loadScene">重试</el-button>
    </div>

    <section v-else-if="scene" ref="shellRef" class="scene-shell" :class="{ fullscreen }">
      <div class="scene-stage">
        <GaussianSceneViewport ref="viewportRef" :scene="scene" :admin="adminPreview" />
      </div>
      <aside v-if="!fullscreen" class="scene-info">
        <div class="info-block">
          <span class="info-label">场景资源</span>
          <strong>{{ scene.assetFileName }}</strong>
          <small>{{ scene.assetFormat }} · {{ formatSize(scene.assetSizeBytes) }}</small>
        </div>
        <div class="info-block">
          <span class="info-label">操作方式</span>
          <p><b>旋转</b> 按住鼠标左键拖动</p>
          <p><b>缩放</b> 滚动鼠标滚轮</p>
          <p><b>平移</b> 按住鼠标右键拖动</p>
        </div>
        <div v-if="scene.agentId || scene.digitalHumanProfileId" class="info-block">
          <span class="info-label">已绑定能力</span>
          <el-tag v-if="scene.agentId" size="small" effect="plain">智能体 #{{ scene.agentId }}</el-tag>
          <el-tag v-if="scene.digitalHumanProfileId" size="small" type="success" effect="plain">
            数字人配置 #{{ scene.digitalHumanProfileId }}
          </el-tag>
        </div>
        <div class="info-block tips">
          <span class="info-label">性能提示</span>
          <p>首次打开会下载场景文件，加载完成后可离线旋转查看当前资源。</p>
          <p>建议使用开启硬件加速的 Chrome 或 Edge；低配设备可切换为压缩的 SPZ / KSPLAT 资源。</p>
        </div>
      </aside>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import GaussianSceneViewport from '@/components/GaussianSceneViewport.vue'
import {
  getAdminGaussianScene,
  getGaussianScene,
  type GaussianScene,
} from '@/api/gaussianScene'
import { extractErrorMessage } from '@/api/request'

const route = useRoute()
const router = useRouter()
const adminPreview = computed(() => route.meta.gaussianAdmin === true)
const scene = ref<GaussianScene | null>(null)
const loading = ref(false)
const loadError = ref('')
const fullscreen = ref(false)
const shellRef = ref<HTMLElement | null>(null)
const viewportRef = ref<InstanceType<typeof GaussianSceneViewport> | null>(null)

function formatSize(bytes: number) {
  if (bytes >= 1024 * 1024 * 1024) return `${(bytes / 1024 / 1024 / 1024).toFixed(2)} GB`
  if (bytes >= 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`
  return `${Math.max(0, Math.round(bytes / 1024))} KB`
}

async function loadScene() {
  const id = String(route.params.id || '').trim()
  if (!id) {
    loadError.value = '缺少场景标识'
    return
  }
  loading.value = true
  loadError.value = ''
  try {
    scene.value = adminPreview.value
      ? await getAdminGaussianScene(id)
      : await getGaussianScene(id)
  } catch (caught) {
    loadError.value = extractErrorMessage(caught)
  } finally {
    loading.value = false
  }
}

function goBack() {
  void router.push(adminPreview.value ? '/system/gaussian-scenes' : '/gaussian-scenes')
}

async function toggleFullscreen() {
  const shell = shellRef.value
  if (!shell) return
  if (document.fullscreenElement === shell) {
    await document.exitFullscreen().catch(() => undefined)
    return
  }
  if (typeof shell.requestFullscreen === 'function') {
    try {
      await shell.requestFullscreen()
      return
    } catch {
      // 浏览器不支持时使用页面内全屏样式兜底。
    }
  }
  fullscreen.value = !fullscreen.value
}

function syncFullscreen() {
  fullscreen.value = document.fullscreenElement === shellRef.value
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && fullscreen.value && document.fullscreenElement !== shellRef.value) {
    fullscreen.value = false
  }
}

onMounted(() => {
  document.addEventListener('fullscreenchange', syncFullscreen)
  document.addEventListener('keydown', onKeydown)
  void loadScene()
})

onBeforeUnmount(() => {
  document.removeEventListener('fullscreenchange', syncFullscreen)
  document.removeEventListener('keydown', onKeydown)
  if (document.fullscreenElement === shellRef.value) void document.exitFullscreen().catch(() => undefined)
})
</script>

<style scoped>
.gs-detail-page {
  display: flex;
  min-height: 0;
  flex-direction: column;
  gap: 14px;
}

.head-copy {
  min-width: 0;
}

.head-copy :deep(.el-button) {
  margin: 0 0 8px -8px;
}

.title-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 9px;
}

.head-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.scene-shell {
  display: grid;
  min-height: 560px;
  height: calc(100vh - 205px);
  grid-template-columns: minmax(0, 1fr) 280px;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 16px;
  background: #07131f;
  box-shadow: var(--hg-shadow);
}

.scene-shell.fullscreen,
.scene-shell:fullscreen {
  position: fixed;
  inset: 0;
  z-index: 3000;
  width: 100vw;
  height: 100vh;
  max-height: none;
  grid-template-columns: 1fr;
  border: 0;
  border-radius: 0;
}

.scene-stage {
  position: relative;
  min-width: 0;
  min-height: 0;
}

.scene-info {
  display: flex;
  min-height: 0;
  flex-direction: column;
  gap: 14px;
  overflow: auto;
  padding: 16px;
  border-left: 1px solid rgba(145, 210, 229, 0.15);
  background: linear-gradient(180deg, #0d2438, #091a2a);
  color: #dff5fb;
}

.info-block {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
  padding: 12px;
  border: 1px solid rgba(137, 207, 228, 0.14);
  border-radius: 11px;
  background: rgba(255, 255, 255, 0.025);
}

.info-block strong {
  max-width: 100%;
  overflow: hidden;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.info-block small,
.info-block p {
  margin: 0;
  color: #9ebdca;
  font-size: 12px;
  line-height: 1.65;
}

.info-block p b {
  color: #dff5fb;
  font-weight: 600;
}

.info-label {
  color: #64d7dc;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}

.scene-loading,
.scene-error {
  display: flex;
  min-height: 420px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  color: var(--text-2);
  text-align: center;
}

.loading-orb {
  width: 28px;
  height: 28px;
  border: 2px solid rgba(50, 160, 170, 0.2);
  border-top-color: var(--brand);
  border-radius: 50%;
  animation: loading-spin 0.8s linear infinite;
}

@keyframes loading-spin {
  to { transform: rotate(360deg); }
}

@media (max-width: 980px) {
  .scene-shell {
    height: auto;
    grid-template-columns: 1fr;
  }

  .scene-stage {
    height: 62vh;
    min-height: 420px;
  }

  .scene-info {
    border-top: 1px solid rgba(145, 210, 229, 0.15);
    border-left: 0;
  }
}
</style>
