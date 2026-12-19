<template>
  <canvas ref="canvasRef" class="starfield" />
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import * as THREE from 'three'

const canvasRef = ref<HTMLCanvasElement | null>(null)

let renderer: THREE.WebGLRenderer | null = null
let scene: THREE.Scene | null = null
let camera: THREE.PerspectiveCamera | null = null
let points: THREE.Points | null = null
let animationId = 0
let resizeHandler: (() => void) | null = null

const geometries: THREE.BufferGeometry[] = []
const materials: THREE.Material[] = []
const planets: { mesh: THREE.Mesh; radius: number; speed: number; tilt: number; angle: number }[] = []

interface PlanetSpec {
  radius: number
  size: number
  color: number
  speed: number
  tilt: number
  ring?: boolean
}

/** 各行星的轨道半径、大小、颜色、公转速度与轨道倾角。 */
const PLANET_SPECS: PlanetSpec[] = [
  { radius: 17, size: 1.35, color: 0x66d0ff, speed: 0.009, tilt: 0.04 },
  { radius: 25, size: 0.95, color: 0xffb066, speed: 0.0065, tilt: -0.03 },
  { radius: 33, size: 1.6, color: 0x58e0b0, speed: 0.0048, tilt: 0.06 },
  { radius: 42, size: 1.15, color: 0xff8ad0, speed: 0.0036, tilt: -0.07 },
  { radius: 52, size: 1.9, color: 0x9aa8ff, speed: 0.0025, tilt: 0.09, ring: true },
]

function init() {
  if (!canvasRef.value) return

  try {
    renderer = new THREE.WebGLRenderer({ canvas: canvasRef.value, antialias: true, alpha: true })
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2))

    scene = new THREE.Scene()
    camera = new THREE.PerspectiveCamera(60, 1, 0.1, 1000)
    camera.position.z = 100

    buildStarfield()
    buildLights()
    buildSolarSystem()

    resizeHandler = () => resize()
    window.addEventListener('resize', resizeHandler)
    resize()
    animate()
  } catch (error) {
    console.warn('[starfield] WebGL 初始化失败，已降级为纯渐变背景', error)
    dispose()
  }
}

/** 背景星空：在球形壳内随机撒星点。 */
function buildStarfield() {
  const count = 1100
  const positions = new Float32Array(count * 3)
  const colors = new Float32Array(count * 3)
  const color = new THREE.Color()
  for (let i = 0; i < count; i++) {
    const radius = 180 + Math.random() * 300
    const theta = Math.random() * Math.PI * 2
    const phi = Math.acos(2 * Math.random() - 1)
    positions[i * 3] = radius * Math.sin(phi) * Math.cos(theta)
    positions[i * 3 + 1] = radius * Math.sin(phi) * Math.sin(theta)
    positions[i * 3 + 2] = radius * Math.cos(phi)

    const t = Math.random()
    if (t < 0.72) color.setHSL(0.6, 0.35, 0.7 + Math.random() * 0.3)
    else if (t < 0.88) color.setHSL(0.12, 0.6, 0.7)
    else color.setHSL(0.85, 0.55, 0.82)
    colors[i * 3] = color.r
    colors[i * 3 + 1] = color.g
    colors[i * 3 + 2] = color.b
  }

  const geometry = new THREE.BufferGeometry()
  geometry.setAttribute('position', new THREE.BufferAttribute(positions, 3))
  geometry.setAttribute('color', new THREE.BufferAttribute(colors, 3))
  const material = new THREE.PointsMaterial({
    size: 1.1,
    vertexColors: true,
    sizeAttenuation: true,
    transparent: true,
    opacity: 0.9,
    depthWrite: false,
  })
  points = new THREE.Points(geometry, material)
  scene!.add(points)
  geometries.push(geometry)
  materials.push(material)
}

/** 灯光：太阳点光源 + 微弱环境光，让行星有明暗面。 */
function buildLights() {
  scene!.add(new THREE.AmbientLight(0x445566, 1.0))
  const sunLight = new THREE.PointLight(0xffdd99, 3.2, 500, 1.5)
  sunLight.position.set(0, 0, 0)
  scene!.add(sunLight)
}

/** 迷你太阳系：中心太阳 + 环绕行星（带土星环）。 */
function buildSolarSystem() {
  // 太阳本体
  const sunGeo = new THREE.SphereGeometry(4.2, 48, 48)
  const sunMat = new THREE.MeshBasicMaterial({ color: 0xffc855 })
  const sun = new THREE.Mesh(sunGeo, sunMat)
  scene!.add(sun)
  geometries.push(sunGeo)
  materials.push(sunMat)

  // 太阳光晕（半透明叠加层）
  const haloGeo = new THREE.SphereGeometry(5.4, 48, 48)
  const haloMat = new THREE.MeshBasicMaterial({
    color: 0xffaa33,
    transparent: true,
    opacity: 0.22,
    blending: THREE.AdditiveBlending,
    depthWrite: false,
  })
  const halo = new THREE.Mesh(haloGeo, haloMat)
  scene!.add(halo)
  geometries.push(haloGeo)
  materials.push(haloMat)

  // 行星
  for (const spec of PLANET_SPECS) {
    const geo = new THREE.SphereGeometry(spec.size, 32, 32)
    const mat = new THREE.MeshStandardMaterial({
      color: spec.color,
      emissive: new THREE.Color(spec.color),
      emissiveIntensity: 0.3,
      roughness: 0.7,
      metalness: 0.1,
    })
    const mesh = new THREE.Mesh(geo, mat)
    scene!.add(mesh)
    geometries.push(geo)
    materials.push(mat)

    if (spec.ring) {
      const ringGeo = new THREE.RingGeometry(spec.size * 1.4, spec.size * 2.1, 64)
      const ringMat = new THREE.MeshBasicMaterial({
        color: 0xd8c9a8,
        side: THREE.DoubleSide,
        transparent: true,
        opacity: 0.65,
      })
      const ring = new THREE.Mesh(ringGeo, ringMat)
      ring.rotation.x = Math.PI / 2.4
      mesh.add(ring)
      geometries.push(ringGeo)
      materials.push(ringMat)
    }

    planets.push({
      mesh,
      radius: spec.radius,
      speed: spec.speed,
      tilt: spec.tilt,
      angle: Math.random() * Math.PI * 2,
    })
  }
}

function resize() {
  if (!renderer || !camera || !canvasRef.value) return
  const width = canvasRef.value.clientWidth
  const height = canvasRef.value.clientHeight
  if (width === 0 || height === 0) return
  renderer.setSize(width, height, false)
  camera.aspect = width / height
  camera.updateProjectionMatrix()
}

function animate() {
  if (!renderer || !scene || !camera || !points) return
  animationId = requestAnimationFrame(animate)

  points.rotation.y += 0.00035
  points.rotation.x += 0.00007

  for (const planet of planets) {
    planet.angle += planet.speed
    planet.mesh.position.x = Math.cos(planet.angle) * planet.radius
    planet.mesh.position.z = Math.sin(planet.angle) * planet.radius
    planet.mesh.position.y = Math.sin(planet.angle * 1.7) * planet.tilt * planet.radius
    planet.mesh.rotation.y += 0.01
  }

  camera.position.z = 100 + Math.sin(performance.now() * 0.00005) * 7
  renderer.render(scene, camera)
}

function dispose() {
  cancelAnimationFrame(animationId)
  if (resizeHandler) window.removeEventListener('resize', resizeHandler)
  geometries.forEach((g) => g.dispose())
  materials.forEach((m) => m.dispose())
  renderer?.dispose()
  renderer = null
}

onMounted(init)
onUnmounted(dispose)
</script>

<style scoped>
.starfield {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  display: block;
}
</style>
