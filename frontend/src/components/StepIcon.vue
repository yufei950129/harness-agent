<script setup lang="ts">
/**
 * 过程日志行的图标。
 *
 * 统一 16 网格、线性描边，颜色继承 currentColor，由父级决定灰/蓝/红，
 * 这样进行中、失败等状态不用各写一套图标。
 */
defineProps<{ kind: string }>()

/** 图标用 path 描述，一个图标可以有多条线。 */
const ICONS: Record<string, string[]> = {
  // 运行命令：终端窗口 + 提示符
  terminal: [
    'M2.5 3.5h11a1 1 0 0 1 1 1v7a1 1 0 0 1-1 1h-11a1 1 0 0 1-1-1v-7a1 1 0 0 1 1-1Z',
    'M4.6 6.6 6.4 8.4 4.6 10.2',
    'M8.4 10.4h3',
  ],
  // 写入/编辑文件：铅笔
  pencil: [
    'M13.4 2.6a1.5 1.5 0 0 0-2.1 0L2.9 11l-.8 2.9 2.9-.8L13.4 4.7a1.5 1.5 0 0 0 0-2.1Z',
    'M10.6 3.6 12.4 5.4',
  ],
  // 读取文件：纸张 + 折角
  read: [
    'M4 2.5h5l3.2 3.2v8.3a.9.9 0 0 1-.9.9H4a.9.9 0 0 1-.9-.9V3.4a.9.9 0 0 1 .9-.9Z',
    'M8.8 2.6v3.2h3.2',
  ],
  // 模型推理：火花
  spark: [
    'M7 2.2l1.2 2.7 2.7 1.2-2.7 1.2L7 10l-1.2-2.7L3.1 6.1l2.7-1.2L7 2.2Z',
    'M11.8 9.6l.7 1.5 1.5.7-1.5.7-.7 1.5-.7-1.5-1.5-.7 1.5-.7.7-1.5Z',
  ],
  // 抓取网页：地球
  globe: [
    'M8 2.2a5.8 5.8 0 1 1 0 11.6A5.8 5.8 0 0 1 8 2.2Z',
    'M2.4 8h11.2',
    'M8 2.4c1.6 1.5 2.4 3.6 2.4 5.6S9.6 12.1 8 13.6C6.4 12.1 5.6 10 5.6 8s.8-4.1 2.4-5.6Z',
  ],
  // 搜索：放大镜
  search: [
    'M6.9 2.4a4.5 4.5 0 1 1 0 9 4.5 4.5 0 0 1 0-9Z',
    'M10.4 10.4 13.6 13.6',
  ],
  // 默认：小圆点
  dot: ['M8 6.2a1.8 1.8 0 1 1 0 3.6 1.8 1.8 0 0 1 0-3.6Z'],
}
</script>

<template>
  <svg class="step-icon" viewBox="0 0 16 16" fill="none" aria-hidden="true">
    <path
      v-for="(d, i) in ICONS[kind] ?? ICONS.dot"
      :key="i"
      :d="d"
      stroke="currentColor"
      stroke-width="1.25"
      stroke-linecap="round"
      stroke-linejoin="round"
    />
  </svg>
</template>

<style scoped>
.step-icon {
  width: 14px;
  height: 14px;
  flex-shrink: 0;
}
</style>
