<template>
  <el-dialog v-model="visible" title="绘图" width="560px">
    <div class="draw-toolbar">
      <el-color-picker v-model="color" size="small" :disabled="tool === 'eraser'" />
      <el-button size="small" :type="tool === 'pen' ? 'primary' : 'default'" @click="tool = 'pen'">
        画笔
      </el-button>
      <el-button
        size="small"
        :type="tool === 'eraser' ? 'primary' : 'default'"
        @click="tool = 'eraser'"
      >
        橡皮擦
      </el-button>
      <el-button size="small" @click="clear">清空</el-button>
    </div>
    <canvas
      ref="canvasRef"
      class="draw-canvas"
      width="520"
      height="360"
      @pointerdown="onDown"
      @pointermove="onMove"
      @pointerup="onUp"
      @pointerleave="onUp"
    />
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" @click="insert">插入</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'

const visible = defineModel<boolean>({ required: true })
const emit = defineEmits<{ insert: [dataUrl: string] }>()

const canvasRef = ref<HTMLCanvasElement>()
const color = ref('#000000')
const tool = ref<'pen' | 'eraser'>('pen')
const drawing = ref(false)

let ctx: CanvasRenderingContext2D | null = null
let lastX = 0
let lastY = 0

function ensureCanvas() {
  if (!ctx && canvasRef.value) {
    ctx = canvasRef.value.getContext('2d')
    if (ctx) {
      ctx.lineCap = 'round'
      ctx.lineJoin = 'round'
      ctx.fillStyle = '#ffffff'
      ctx.fillRect(0, 0, canvasRef.value.width, canvasRef.value.height)
    }
  }
  return ctx
}

watch(visible, (v) => {
  if (v) {
    tool.value = 'pen'
    color.value = '#000000'
    nextTick(() => {
      ctx = null
      ensureCanvas()
    })
  }
})

function pos(event: PointerEvent) {
  const canvas = canvasRef.value!
  const rect = canvas.getBoundingClientRect()
  return {
    x: ((event.clientX - rect.left) * canvas.width) / rect.width,
    y: ((event.clientY - rect.top) * canvas.height) / rect.height,
  }
}

function applyStyle(c: CanvasRenderingContext2D) {
  c.lineWidth = tool.value === 'eraser' ? 24 : 4
  c.strokeStyle = tool.value === 'eraser' ? 'rgba(0,0,0,1)' : color.value
  c.globalCompositeOperation = tool.value === 'eraser' ? 'destination-out' : 'source-over'
}

function onDown(event: PointerEvent) {
  const c = ensureCanvas()
  if (!c || !canvasRef.value) return
  const p = pos(event)
  drawing.value = true
  lastX = p.x
  lastY = p.y
  applyStyle(c)
  c.beginPath()
  c.arc(p.x, p.y, tool.value === 'eraser' ? 12 : 2, 0, Math.PI * 2)
  c.fill()
}

function onMove(event: PointerEvent) {
  const c = ensureCanvas()
  if (!c || !drawing.value) return
  const p = pos(event)
  applyStyle(c)
  c.beginPath()
  c.moveTo(lastX, lastY)
  c.lineTo(p.x, p.y)
  c.stroke()
  lastX = p.x
  lastY = p.y
}

function onUp() {
  drawing.value = false
}

function clear() {
  const c = ensureCanvas()
  if (!c || !canvasRef.value) return
  c.globalCompositeOperation = 'source-over'
  c.clearRect(0, 0, canvasRef.value.width, canvasRef.value.height)
  c.fillStyle = '#ffffff'
  c.fillRect(0, 0, canvasRef.value.width, canvasRef.value.height)
}

function insert() {
  if (!canvasRef.value) return
  emit('insert', canvasRef.value.toDataURL('image/png'))
  visible.value = false
}
</script>

<style scoped>
.draw-toolbar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}
.draw-canvas {
  display: block;
  width: 100%;
  height: auto;
  background: #fff;
  border: 1px solid #ebeef5;
  border-radius: 6px;
  cursor: crosshair;
  touch-action: none;
}
</style>
