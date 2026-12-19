<template>
  <div class="ocean-bg" aria-hidden="true">
    <canvas ref="canvasRef" class="ocean-canvas" />
    <div class="ocean-vignette" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import * as THREE from 'three'

const canvasRef = ref<HTMLCanvasElement | null>(null)

let renderer: THREE.WebGLRenderer | null = null
let scene: THREE.Scene | null = null
let camera: THREE.PerspectiveCamera | null = null
let animationId = 0
let resizeHandler: (() => void) | null = null
let fish: THREE.Group | null = null
let tailPivot: THREE.Group | null = null
let dorsalFin: THREE.Mesh | null = null
let leftFin: THREE.Mesh | null = null
let rightFin: THREE.Mesh | null = null
let bubbles: THREE.Points | null = null
let bubbleSpeeds: Float32Array | null = null
let rayGroup: THREE.Group | null = null

const disposables: Array<{ dispose: () => void }> = []

function init() {
  if (!canvasRef.value) return
  try {
    renderer = new THREE.WebGLRenderer({
      canvas: canvasRef.value,
      antialias: true,
      alpha: true,
      powerPreference: 'high-performance',
    })
    renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2))
    renderer.outputColorSpace = THREE.SRGBColorSpace
    renderer.toneMapping = THREE.ACESFilmicToneMapping
    renderer.toneMappingExposure = 1.1

    scene = new THREE.Scene()
    scene.fog = new THREE.FogExp2(0x031827, 0.035)

    camera = new THREE.PerspectiveCamera(42, 1, 0.1, 120)
    camera.position.set(0, 1.2, 13)
    camera.lookAt(0, 0.4, 0)

    buildLights()
    buildSeabed()
    buildWaterRays()
    buildBubbles()
    fish = buildFish()
    scene.add(fish)

    resizeHandler = resize
    window.addEventListener('resize', resizeHandler)
    resize()
    animate()
  } catch (error) {
    console.warn('[ocean-fish] WebGL 初始化失败，使用渐变海景降级', error)
    dispose()
  }
}

function buildLights() {
  scene!.add(new THREE.HemisphereLight(0x7bdcff, 0x03101a, 1.8))
  const moon = new THREE.DirectionalLight(0xa5ecff, 3.2)
  moon.position.set(-4, 8, 7)
  scene!.add(moon)
  const rim = new THREE.PointLight(0x2dd4bf, 35, 28, 2)
  rim.position.set(4, 2, -2)
  scene!.add(rim)
  const warm = new THREE.PointLight(0x38bdf8, 22, 24, 2)
  warm.position.set(-5, -1, 5)
  scene!.add(warm)
}

function buildSeabed() {
  const geometry = new THREE.PlaneGeometry(56, 36, 36, 24)
  const position = geometry.attributes.position as THREE.BufferAttribute
  for (let i = 0; i < position.count; i += 1) {
    const x = position.getX(i)
    const y = position.getY(i)
    const ridge =
      Math.sin(x * 0.42) * 0.42 +
      Math.cos(y * 0.55) * 0.3 +
      Math.sin((x + y) * 0.18) * 0.55
    position.setZ(i, ridge)
  }
  geometry.computeVertexNormals()
  const material = new THREE.MeshStandardMaterial({
    color: 0x06344a,
    roughness: 0.94,
    metalness: 0.02,
    flatShading: true,
  })
  const floor = new THREE.Mesh(geometry, material)
  floor.rotation.x = -Math.PI / 2.05
  floor.position.set(0, -5.3, -7)
  scene!.add(floor)
  disposables.push(geometry, material)

  const moundGeometry = new THREE.IcosahedronGeometry(2.4, 1)
  const moundMaterial = new THREE.MeshStandardMaterial({
    color: 0x06445a,
    roughness: 0.9,
    flatShading: true,
    transparent: true,
    opacity: 0.72,
  })
  for (let i = 0; i < 7; i += 1) {
    const mound = new THREE.Mesh(moundGeometry, moundMaterial)
    mound.position.set(
      -12 + i * 4.1,
      -5 + Math.random() * 0.6,
      -8 - Math.random() * 3,
    )
    mound.scale.set(1.2 + Math.random(), 0.42 + Math.random() * 0.35, 0.8 + Math.random())
    mound.rotation.y = Math.random() * Math.PI
    scene!.add(mound)
  }
  disposables.push(moundGeometry, moundMaterial)
}

function buildWaterRays() {
  rayGroup = new THREE.Group()
  const geometry = new THREE.PlaneGeometry(1.6, 24)
  for (let i = 0; i < 5; i += 1) {
    const material = new THREE.MeshBasicMaterial({
      color: i % 2 === 0 ? 0x67e8f9 : 0x38bdf8,
      transparent: true,
      opacity: 0.035 + i * 0.004,
      blending: THREE.AdditiveBlending,
      side: THREE.DoubleSide,
      depthWrite: false,
    })
    const ray = new THREE.Mesh(geometry, material)
    ray.position.set(-9 + i * 4.4, 6.5, -4 - i * 0.5)
    ray.rotation.z = -0.2 + i * 0.08
    ray.rotation.y = 0.18
    rayGroup.add(ray)
    disposables.push(material)
  }
  scene!.add(rayGroup)
  disposables.push(geometry)
}

function buildBubbles() {
  const count = 210
  const positions = new Float32Array(count * 3)
  bubbleSpeeds = new Float32Array(count)
  for (let i = 0; i < count; i += 1) {
    positions[i * 3] = -15 + Math.random() * 30
    positions[i * 3 + 1] = -5 + Math.random() * 15
    positions[i * 3 + 2] = -8 + Math.random() * 13
    bubbleSpeeds[i] = 0.012 + Math.random() * 0.035
  }
  const geometry = new THREE.BufferGeometry()
  geometry.setAttribute('position', new THREE.BufferAttribute(positions, 3))
  const texture = createBubbleTexture()
  const material = new THREE.PointsMaterial({
    color: 0x8fe7ff,
    size: 0.12,
    map: texture,
    transparent: true,
    opacity: 0.72,
    depthWrite: false,
    blending: THREE.AdditiveBlending,
    sizeAttenuation: true,
  })
  bubbles = new THREE.Points(geometry, material)
  scene!.add(bubbles)
  disposables.push(geometry, material, texture)
}

function createBubbleTexture() {
  const canvas = document.createElement('canvas')
  canvas.width = 64
  canvas.height = 64
  const context = canvas.getContext('2d')!
  const gradient = context.createRadialGradient(28, 24, 2, 32, 32, 29)
  gradient.addColorStop(0, 'rgba(255,255,255,0.95)')
  gradient.addColorStop(0.18, 'rgba(190,245,255,0.75)')
  gradient.addColorStop(0.7, 'rgba(100,220,255,0.16)')
  gradient.addColorStop(1, 'rgba(100,220,255,0)')
  context.fillStyle = gradient
  context.fillRect(0, 0, 64, 64)
  const texture = new THREE.CanvasTexture(canvas)
  texture.colorSpace = THREE.SRGBColorSpace
  return texture
}

function buildFish() {
  const root = new THREE.Group()
  root.scale.setScalar(0.88)

  const bodyMaterial = new THREE.MeshStandardMaterial({
    color: 0x2d9ce8,
    roughness: 0.32,
    metalness: 0.08,
    emissive: 0x075985,
    emissiveIntensity: 0.28,
  })
  const bodyGeometry = new THREE.SphereGeometry(1, 32, 22)
  const body = new THREE.Mesh(bodyGeometry, bodyMaterial)
  body.scale.set(1.58, 0.92, 0.78)
  root.add(body)
  disposables.push(bodyGeometry, bodyMaterial)

  const bellyMaterial = new THREE.MeshStandardMaterial({
    color: 0xb7f2ff,
    roughness: 0.5,
    transparent: true,
    opacity: 0.48,
  })
  const bellyGeometry = new THREE.SphereGeometry(1, 28, 18)
  const belly = new THREE.Mesh(bellyGeometry, bellyMaterial)
  belly.scale.set(1.31, 0.48, 0.71)
  belly.position.set(0.04, -0.34, 0.02)
  root.add(belly)
  disposables.push(bellyGeometry, bellyMaterial)

  tailPivot = new THREE.Group()
  tailPivot.position.x = -1.43
  const tailShape = new THREE.Shape()
  tailShape.moveTo(0, 0)
  tailShape.bezierCurveTo(-0.45, 0.42, -1.05, 0.78, -1.35, 0.64)
  tailShape.quadraticCurveTo(-1.05, 0.18, -0.9, 0)
  tailShape.quadraticCurveTo(-1.1, -0.22, -1.35, -0.64)
  tailShape.bezierCurveTo(-1.02, -0.8, -0.4, -0.44, 0, 0)
  const tailGeometry = new THREE.ShapeGeometry(tailShape, 20)
  const tailMaterial = new THREE.MeshStandardMaterial({
    color: 0x2563eb,
    emissive: 0x0c4a6e,
    emissiveIntensity: 0.32,
    roughness: 0.38,
    side: THREE.DoubleSide,
  })
  const tail = new THREE.Mesh(tailGeometry, tailMaterial)
  tail.position.z = -0.03
  const tailBack = new THREE.Mesh(tailGeometry, tailMaterial)
  tailBack.position.z = 0.03
  tailPivot.add(tail, tailBack)
  root.add(tailPivot)
  disposables.push(tailGeometry, tailMaterial)

  const finShape = new THREE.Shape()
  finShape.moveTo(0, 0)
  finShape.quadraticCurveTo(-0.2, 0.68, 0.33, 0.78)
  finShape.quadraticCurveTo(0.86, 0.52, 0.72, 0)
  const dorsalGeometry = new THREE.ShapeGeometry(finShape, 16)
  const dorsalMaterial = new THREE.MeshStandardMaterial({
    color: 0x38bdf8,
    emissive: 0x0369a1,
    emissiveIntensity: 0.35,
    side: THREE.DoubleSide,
    roughness: 0.42,
  })
  dorsalFin = new THREE.Mesh(dorsalGeometry, dorsalMaterial)
  dorsalFin.position.set(0.05, 0.63, 0)
  root.add(dorsalFin)
  disposables.push(dorsalGeometry, dorsalMaterial)

  const pectoralShape = new THREE.Shape()
  pectoralShape.moveTo(0, 0)
  pectoralShape.quadraticCurveTo(0.4, -0.55, 0.12, -0.82)
  pectoralShape.quadraticCurveTo(-0.42, -0.62, 0, 0)
  const pectoralGeometry = new THREE.ShapeGeometry(pectoralShape, 12)
  const pectoralMaterial = new THREE.MeshStandardMaterial({
    color: 0x60c8ff,
    transparent: true,
    opacity: 0.82,
    side: THREE.DoubleSide,
    roughness: 0.45,
  })
  leftFin = new THREE.Mesh(pectoralGeometry, pectoralMaterial)
  leftFin.position.set(0.2, -0.04, 0.73)
  leftFin.rotation.x = 0.55
  rightFin = leftFin.clone()
  rightFin.position.z = -0.73
  rightFin.rotation.x = -0.55
  root.add(leftFin, rightFin)
  disposables.push(pectoralGeometry, pectoralMaterial)

  const eyeWhiteGeometry = new THREE.SphereGeometry(0.17, 20, 16)
  const eyeWhiteMaterial = new THREE.MeshStandardMaterial({
    color: 0xf8fdff,
    roughness: 0.18,
  })
  const pupilGeometry = new THREE.SphereGeometry(0.082, 16, 12)
  const pupilMaterial = new THREE.MeshStandardMaterial({ color: 0x071320, roughness: 0.1 })
  for (const z of [-0.6, 0.6]) {
    const eye = new THREE.Mesh(eyeWhiteGeometry, eyeWhiteMaterial)
    eye.position.set(1.08, 0.2, z)
    const pupil = new THREE.Mesh(pupilGeometry, pupilMaterial)
    pupil.position.set(1.235, 0.21, z * 1.01)
    root.add(eye, pupil)
  }
  disposables.push(eyeWhiteGeometry, eyeWhiteMaterial, pupilGeometry, pupilMaterial)

  const mouthGeometry = new THREE.TorusGeometry(0.19, 0.026, 8, 24, Math.PI * 0.75)
  const mouthMaterial = new THREE.MeshStandardMaterial({ color: 0x0b3a57, roughness: 0.5 })
  const mouth = new THREE.Mesh(mouthGeometry, mouthMaterial)
  mouth.position.set(1.55, -0.14, 0)
  mouth.rotation.y = Math.PI / 2
  mouth.rotation.z = -0.25
  root.add(mouth)
  disposables.push(mouthGeometry, mouthMaterial)

  return root
}

function resize() {
  if (!renderer || !camera || !canvasRef.value) return
  const width = canvasRef.value.clientWidth
  const height = canvasRef.value.clientHeight
  renderer.setSize(width, height, false)
  camera.aspect = width / Math.max(1, height)
  camera.updateProjectionMatrix()
}

function animate() {
  if (!renderer || !scene || !camera) return
  animationId = requestAnimationFrame(animate)
  const time = performance.now() * 0.001

  if (fish && tailPivot) {
    const t = time * 0.22
    const x = Math.sin(t) * 7.1 - 1.2
    const z = Math.sin(t * 1.37) * 2.2 - 1.3
    const baseY = camera.aspect < 0.9 ? 3.7 : 1.25
    const y = baseY + Math.sin(t * 1.9) * 0.55
    const dx = Math.cos(t) * 7.1
    const dz = Math.cos(t * 1.37) * 2.2 * 1.37
    const targetAngle = Math.atan2(-dz, dx)
    fish.position.set(x, y, z)
    fish.rotation.y = lerpAngle(fish.rotation.y, targetAngle, 0.045)
    fish.rotation.z = Math.sin(t * 3.5) * 0.025 - dz * 0.008

    tailPivot.rotation.y = Math.sin(time * 7.4) * 0.48
    if (dorsalFin) dorsalFin.rotation.y = Math.sin(time * 4.2) * 0.1
    if (leftFin) leftFin.rotation.x = 0.55 + Math.sin(time * 5.2) * 0.28
    if (rightFin) rightFin.rotation.x = -0.55 - Math.sin(time * 5.2) * 0.28
  }

  if (bubbles && bubbleSpeeds) {
    const position = bubbles.geometry.attributes.position as THREE.BufferAttribute
    for (let i = 0; i < bubbleSpeeds.length; i += 1) {
      let y = position.getY(i) + bubbleSpeeds[i]
      if (y > 9) {
        y = -5.5
        position.setX(i, -15 + Math.random() * 30)
        position.setZ(i, -8 + Math.random() * 13)
      }
      position.setY(i, y)
      position.setX(i, position.getX(i) + Math.sin(time * 0.8 + i) * 0.0008)
    }
    position.needsUpdate = true
  }

  if (rayGroup) {
    rayGroup.children.forEach((ray, index) => {
      ray.rotation.z = -0.2 + index * 0.08 + Math.sin(time * 0.18 + index) * 0.035
      ;(ray as THREE.Mesh<THREE.BufferGeometry, THREE.MeshBasicMaterial>).material.opacity =
        0.03 + (Math.sin(time * 0.36 + index) + 1) * 0.012
    })
  }

  camera.position.x = Math.sin(time * 0.08) * 0.55
  camera.position.y = 1.2 + Math.sin(time * 0.11) * 0.2
  camera.lookAt(0, 0.3, 0)
  renderer.render(scene, camera)
}

function lerpAngle(from: number, to: number, alpha: number) {
  let delta = ((to - from + Math.PI) % (Math.PI * 2)) - Math.PI
  if (delta < -Math.PI) delta += Math.PI * 2
  return from + delta * alpha
}

function dispose() {
  cancelAnimationFrame(animationId)
  if (resizeHandler) window.removeEventListener('resize', resizeHandler)
  disposables.forEach((item) => item.dispose())
  renderer?.dispose()
  renderer = null
  scene = null
  camera = null
}

onMounted(init)
onUnmounted(dispose)
</script>

<style scoped>
.ocean-bg {
  position: fixed;
  inset: 0;
  overflow: hidden;
  background:
    radial-gradient(circle at 28% 18%, rgba(35, 151, 210, 0.35), transparent 34%),
    radial-gradient(circle at 72% 30%, rgba(14, 116, 144, 0.26), transparent 38%),
    linear-gradient(180deg, #084b72 0%, #06334f 34%, #031b2d 72%, #020d17 100%);
}

.ocean-canvas {
  display: block;
  width: 100%;
  height: 100%;
}

.ocean-vignette {
  position: absolute;
  inset: 0;
  background:
    radial-gradient(ellipse at center, transparent 38%, rgba(0, 8, 15, 0.42) 100%),
    linear-gradient(180deg, rgba(0, 20, 36, 0.04), rgba(0, 8, 15, 0.3));
  pointer-events: none;
}
</style>
