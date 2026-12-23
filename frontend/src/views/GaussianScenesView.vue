<template>
  <div class="hg-view gs-list-page">
    <header class="page-head">
      <div>
        <h1>3D 实景空间</h1>
        <p>打开已发布的 3D 高斯泼溅场景，在浏览器中旋转、缩放和漫游真实空间。</p>
      </div>
      <div class="head-actions">
        <el-button :loading="loading" @click="loadScenes">刷新</el-button>
      </div>
    </header>

    <section class="gs-card-list">
      <div class="gs-list-toolbar">
        <ListSearchBar :loading="loading" @search="searchScenes" @reset="resetSearch">
          <label class="list-query-field">
            <span>场景</span>
            <el-input
              v-model="keyword"
              class="list-query-input"
              clearable
              placeholder="搜索场景名称、描述或格式"
              @keyup.enter="searchScenes"
            />
          </label>
        </ListSearchBar>
      </div>

      <div v-if="loading && !scenes.length" class="gs-empty">正在读取 3D 场景…</div>
      <div v-else-if="!scenes.length" class="gs-empty">
        <div class="empty-cube">3D</div>
        <strong>暂时没有可查看的实景空间</strong>
        <span>管理员在“运维管理 → 3D场景管理”上传并发布后，会显示在这里。</span>
      </div>
      <div v-else class="scene-grid">
        <article v-for="item in scenes" :key="item.id" class="scene-card" @click="openScene(item)">
          <div class="scene-cover">
            <div class="cover-grid" />
            <span class="scene-format">{{ item.assetFormat }}</span>
            <span class="scene-size">{{ formatSize(item.assetSizeBytes) }}</span>
            <div class="cover-mark">
              <svg viewBox="0 0 32 32" fill="none" aria-hidden="true">
                <path d="m16 3 11 6.2v13.5L16 29 5 22.7V9.2L16 3Z" stroke="currentColor" stroke-width="1.5" />
                <path d="m5.4 9.5 10.6 6 10.6-6M16 15.5V29" stroke="currentColor" stroke-width="1.5" />
              </svg>
            </div>
          </div>
          <div class="scene-card-body">
            <div class="scene-title-row">
              <strong>{{ item.name }}</strong>
              <span>打开 →</span>
            </div>
            <p>{{ item.description || '3D 高斯泼溅实景空间' }}</p>
            <div class="scene-meta">
              <span>{{ item.assetFileName }}</span>
              <span>更新于 {{ formatTime(item.updatedAt) }}</span>
            </div>
          </div>
        </article>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import ListSearchBar from '@/components/ListSearchBar.vue'
import { listGaussianScenes, type GaussianScene } from '@/api/gaussianScene'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()
const canView = computed(() => auth.hasPermi('gaussian-scene:view'))
const scenes = ref<GaussianScene[]>([])
const loading = ref(false)
const keyword = ref('')
const appliedKeyword = ref('')
let requestSequence = 0

function formatSize(bytes: number) {
  if (bytes >= 1024 * 1024 * 1024) return `${(bytes / 1024 / 1024 / 1024).toFixed(2)} GB`
  if (bytes >= 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`
  return `${Math.max(0, Math.round(bytes / 1024))} KB`
}

function formatTime(value: string) {
  if (!value) return '—'
  return new Date(value).toLocaleDateString('zh-CN', { month: '2-digit', day: '2-digit' })
}

async function loadScenes() {
  const sequence = ++requestSequence
  loading.value = true
  try {
    const result = await listGaussianScenes(appliedKeyword.value)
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

function openScene(scene: GaussianScene) {
  if (!canView.value) {
    ElMessage.warning('当前账号没有查看 3D 场景权限')
    return
  }
  void router.push(`/gaussian-scenes/${encodeURIComponent(scene.id)}`)
}

onMounted(loadScenes)
</script>

<style scoped>
.gs-list-page {
  display: flex;
  min-height: 0;
  flex-direction: column;
  gap: 14px;
}

.head-actions {
  display: flex;
  gap: 8px;
}

.gs-card-list {
  padding: 15px;
  border: 1px solid var(--line);
  border-radius: 16px;
  background: var(--bg-card);
  box-shadow: var(--hg-shadow);
}

.gs-list-toolbar {
  margin-bottom: 16px;
}

.scene-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 14px;
}

.scene-card {
  overflow: hidden;
  border: 1px solid var(--line-soft);
  border-radius: 14px;
  background: var(--bg-card);
  cursor: pointer;
  transition: transform 0.18s ease, box-shadow 0.18s ease, border-color 0.18s ease;
}

.scene-card:hover {
  border-color: rgba(35, 140, 148, 0.48);
  box-shadow: 0 12px 28px rgba(13, 75, 86, 0.12);
  transform: translateY(-2px);
}

.scene-cover {
  position: relative;
  height: 156px;
  overflow: hidden;
  background:
    radial-gradient(circle at 50% 38%, rgba(86, 220, 226, 0.28), transparent 44%),
    linear-gradient(145deg, #0d3146, #071622 74%);
}

.cover-grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(rgba(128, 223, 235, 0.11) 1px, transparent 1px),
    linear-gradient(90deg, rgba(128, 223, 235, 0.11) 1px, transparent 1px);
  background-size: 22px 22px;
  mask-image: radial-gradient(circle at 50% 55%, #000 16%, transparent 76%);
  transform: perspective(360px) rotateX(57deg) scale(1.35) translateY(20%);
}

.cover-mark {
  position: absolute;
  left: 50%;
  top: 50%;
  width: 64px;
  height: 64px;
  color: #9cf2f4;
  filter: drop-shadow(0 0 16px rgba(80, 225, 233, 0.32));
  transform: translate(-50%, -50%);
}

.cover-mark svg {
  width: 100%;
  height: 100%;
}

.scene-format,
.scene-size {
  position: absolute;
  top: 11px;
  padding: 4px 8px;
  border: 1px solid rgba(163, 231, 244, 0.2);
  border-radius: 999px;
  background: rgba(5, 22, 36, 0.68);
  color: #c5f1f6;
  font-size: 10px;
  font-weight: 650;
  backdrop-filter: blur(6px);
}

.scene-format {
  left: 11px;
}

.scene-size {
  right: 11px;
}

.scene-card-body {
  padding: 13px 14px 14px;
}

.scene-title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.scene-title-row strong {
  overflow: hidden;
  color: var(--text-1);
  font-size: 14px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.scene-title-row span {
  flex: none;
  color: var(--brand);
  font-size: 11px;
}

.scene-card-body p {
  min-height: 36px;
  margin: 8px 0 12px;
  display: -webkit-box;
  overflow: hidden;
  color: var(--text-3);
  font-size: 12px;
  line-height: 1.55;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.scene-meta {
  display: flex;
  flex-direction: column;
  gap: 3px;
  color: var(--text-3);
  font-size: 10px;
}

.scene-meta span:first-child {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.gs-empty {
  display: flex;
  min-height: 280px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 9px;
  color: var(--text-3);
  text-align: center;
}

.gs-empty strong {
  color: var(--text-1);
}

.empty-cube {
  display: grid;
  width: 56px;
  height: 56px;
  place-items: center;
  border-radius: 16px;
  background: linear-gradient(145deg, #dff4f5, #c8e9eb);
  color: var(--brand);
  font-weight: 800;
}
</style>
