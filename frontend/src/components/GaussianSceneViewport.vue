<template>
  <div ref="containerRef" class="gs-viewport">
    <div v-if="loading" class="gs-state-card">
      <span class="gs-spinner" />
      <strong>{{ progress === null ? '正在加载 3D 场景…' : `正在加载 3D 场景 ${Math.round(progress)}%` }}</strong>
      <small>{{ scene.assetFormat }} · {{ formatSize(scene.assetSizeBytes) }}</small>
      <div v-if="progress !== null" class="gs-progress">
        <span :style="{ width: `${progress}%` }" />
      </div>
    </div>

    <div v-else-if="error" class="gs-state-card error">
      <strong>3D 场景加载失败</strong>
      <span>{{ error }}</span>
      <el-button size="small" @click="initialize">重新加载</el-button>
    </div>

    <template v-else>
      <div class="gs-hint">左键拖动旋转 · 滚轮缩放 · 右键拖动平移</div>
      <button type="button" class="gs-reset" @click="resetCamera">重置视角</button>
    </template>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as THREE from 'three'
import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js'
import {
  SparkRenderer,
  SplatFileType,
  SplatMesh,
} from '@sparkjsdev/spark'
import { gaussianSceneAssetUrl, type GaussianScene } from '@/api/gaussianScene'

const props = withDefaults(
  defineProps<{
    scene: GaussianScene
    admin?: boolean
  }>(),
  { admin: false },
)

const containerRef = ref<HTMLDivElement | null>(null)
const loading = ref(true)
const progress = ref<number | null>(null)
const error = ref('')

let generation = 0
let renderer: THREE.WebGLRenderer | null = null
let camera: THREE.PerspectiveCamera | null = null
let scene3d: THREE.Scene | null = null
let controls: OrbitControls | null = null
let spark: SparkRenderer | null = null
let splatMesh: SplatMesh | null = null
let resizeObserver: ResizeObserver | null = null
let defaultPosition = new THREE.Vector3(1.5, 0.5, 2)
let defaultTarget = new THREE.Vector3(0, 0, 0)

const FILE_TYPES: Record<string, SplatFileType> = {
  PLY: SplatFileType.PLY,
  SPZ: SplatFileType.SPZ,
  SPLAT: SplatFileType.SPLAT,
  KSPLAT: SplatFileType.KSPLAT,
}

function formatSize(bytes: number) {
  if (bytes >= 1024 * 1024 * 1024) return `${(bytes / 1024 / 1024 / 1024).toFixed(2)} GB`
  if (bytes >= 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`
  return `${Math.max(0, Math.round(bytes / 1024))} KB`
}

function parseCameraConfig(raw: string | null) {
  if (!raw) return null as Record<string, unknown> | null
  try {
    const parsed = JSON.parse(raw) as unknown
    return parsed && typeof parsed === 'object' && !Array.isArray(parsed)
      ? (parsed as Record<string, unknown>)
      : null
  } catch {
    return null
  }
}

function vectorFrom(value: unknown, fallback: THREE.Vector3) {
  if (!Array.isArray(value) || value.length !== 3) return fallback.clone()
  const numbers = value.map(Number)
  if (numbers.some((item) => !Number.isFinite(item))) return fallback.clone()
  return new THREE.Vector3(numbers[0], numbers[1], numbers[2])
}

function resetCamera() {
  if (!camera || !controls) return
  camera.position.copy(defaultPosition)
  controls.target.copy(defaultTarget)
  camera.lookAt(defaultTarget)
  controls.update()
}

function disposeCurrent() {
  resizeObserver?.disconnect()
  resizeObserver = null
  renderer?.setAnimationLoop(null)
  controls?.dispose()
  controls = null
  if (scene3d && splatMesh) scene3d.remove(splatMesh)
  splatMesh?.dispose()
  splatMesh = null
  spark?.dispose()
  spark = null
  renderer?.dispose()
  renderer?.domElement.remove()
  renderer = null
  camera = null
  scene3d = null
}

function resize() {
  const container = containerRef.value
  if (!container || !renderer || !camera) return
  const width = Math.max(1, container.clientWidth)
  const height = Math.max(1, container.clientHeight)
  renderer.setSize(width, height, false)
  camera.aspect = width / height
  camera.updateProjectionMatrix()
}

async function initialize() {
  const current = ++generation
  disposeCurrent()
  loading.value = true
  progress.value = null
  error.value = ''
  const container = containerRef.value
  if (!container) return

  try {
    const webgl = new THREE.WebGLRenderer({
      antialias: false,
      alpha: false,
      powerPreference: 'high-performance',
    })
    if (current !== generation) {
      webgl.dispose()
      return
    }
    renderer = webgl
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 1.75))
    renderer.outputColorSpace = THREE.SRGBColorSpace
    renderer.domElement.className = 'gs-canvas'
    container.prepend(renderer.domElement)

    const currentScene = new THREE.Scene()
    currentScene.background = new THREE.Color('#081522')
    scene3d = currentScene
    camera = new THREE.PerspectiveCamera(60, 1, 0.01, 1000)
    controls = new OrbitControls(camera, renderer.domElement)
    controls.enableDamping = true
    controls.dampingFactor = 0.075
    controls.screenSpacePanning = true
    controls.zoomToCursor = true

    spark = new SparkRenderer({ renderer })
    currentScene.add(spark)

    const token = localStorage.getItem('token') || ''
    const mesh = new SplatMesh({
      url: gaussianSceneAssetUrl(props.scene.id, props.admin),
      requestHeader: token ? { Authorization: `Bearer ${token}` } : undefined,
      withCredentials: false,
      fileType: FILE_TYPES[props.scene.assetFormat.toUpperCase()],
      fileName: props.scene.assetFileName,
      onProgress: (event) => {
        if (current !== generation) return
        if (event.lengthComputable && event.total > 0) {
          progress.value = Math.max(0, Math.min(100, (event.loaded / event.total) * 100))
        }
      },
    })
    splatMesh = mesh
    currentScene.add(mesh)
    await mesh.initialized
    if (current !== generation || !renderer || !camera || !controls) return

    let box = mesh.getBoundingBox(true)
    if (box.isEmpty()) box = mesh.getBoundingBox(false)
    if (!box.isEmpty()) {
      const center = box.getCenter(new THREE.Vector3())
      const size = box.getSize(new THREE.Vector3())
      mesh.position.sub(center)
      mesh.updateMatrixWorld(true)
      const radius = Math.max(size.length() * 0.5, 0.25)
      defaultTarget = new THREE.Vector3(0, 0, 0)
      defaultPosition = new THREE.Vector3(radius * 0.95, radius * 0.28, radius * 1.25)
      camera.near = Math.max(radius / 1500, 0.001)
      camera.far = Math.max(radius * 120, 1000)
      camera.updateProjectionMatrix()
      controls.minDistance = Math.max(radius * 0.02, 0.01)
      controls.maxDistance = radius * 12

      const config = parseCameraConfig(props.scene.cameraConfig)
      defaultPosition = vectorFrom(config?.position, defaultPosition)
      defaultTarget = vectorFrom(config?.lookAt, defaultTarget)
    }

    resetCamera()
    resize()
    resizeObserver = new ResizeObserver(resize)
    resizeObserver.observe(container)
    renderer.setAnimationLoop(() => {
      controls?.update()
      if (renderer && scene3d && camera) renderer.render(scene3d, camera)
    })
    loading.value = false
  } catch (caught) {
    if (current !== generation) return
    disposeCurrent()
    loading.value = false
    error.value = caught instanceof Error ? caught.message : String(caught)
  }
}

watch(
  () => [props.scene.id, props.scene.assetSha256, props.admin],
  () => void initialize(),
)

onMounted(() => void initialize())

onBeforeUnmount(() => {
  generation += 1
  disposeCurrent()
})

defineExpose({ resetCamera })
</script>

<style scoped>
.gs-viewport {
  position: relative;
  width: 100%;
  height: 100%;
  min-height: 420px;
  overflow: hidden;
  background: radial-gradient(circle at 50% 35%, #12314a, #07131f 72%);
}

.gs-viewport :deep(.gs-canvas) {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  display: block;
}

.gs-state-card {
  position: absolute;
  left: 50%;
  top: 50%;
  z-index: 3;
  display: flex;
  width: min(360px, calc(100% - 32px));
  flex-direction: column;
  align-items: center;
  gap: 9px;
  padding: 22px;
  border: 1px solid rgba(128, 219, 238, 0.24);
  border-radius: 16px;
  background: rgba(6, 23, 38, 0.86);
  color: #e7f7fb;
  text-align: center;
  transform: translate(-50%, -50%);
  backdrop-filter: blur(12px);
}

.gs-state-card.error {
  border-color: rgba(255, 112, 126, 0.34);
  color: #ffd8dd;
}

.gs-state-card small {
  color: #9ec3d2;
}

.gs-spinner {
  width: 28px;
  height: 28px;
  border: 2px solid rgba(159, 229, 248, 0.22);
  border-top-color: #6ee7f2;
  border-radius: 50%;
  animation: gs-spin 0.8s linear infinite;
}

.gs-progress {
  width: 100%;
  height: 4px;
  overflow: hidden;
  border-radius: 999px;
  background: rgba(161, 222, 238, 0.14);
}

.gs-progress span {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: linear-gradient(90deg, #2dd4bf, #60a5fa);
  transition: width 0.16s ease;
}

.gs-hint,
.gs-reset {
  position: absolute;
  z-index: 2;
  border: 1px solid rgba(157, 220, 238, 0.2);
  background: rgba(6, 23, 38, 0.7);
  color: #d7f1f8;
  backdrop-filter: blur(8px);
}

.gs-hint {
  left: 14px;
  bottom: 14px;
  padding: 7px 11px;
  border-radius: 999px;
  font-size: 11px;
  pointer-events: none;
}

.gs-reset {
  right: 14px;
  top: 14px;
  padding: 7px 12px;
  border-radius: 9px;
  font-size: 12px;
  cursor: pointer;
}

.gs-reset:hover {
  border-color: #65dbe8;
  color: #fff;
}

@keyframes gs-spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
