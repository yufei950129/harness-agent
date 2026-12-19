<template>
  <div class="list-pager">
    <span class="pager-summary">
      共 {{ total }} 条 · 第 {{ page }} / {{ totalPages }} 页
    </span>
    <div class="pager-controls">
      <el-select v-model="pageLimit" class="page-size" size="small">
        <el-option v-for="size in sizes" :key="size" :label="`${size} 条/页`" :value="size" />
      </el-select>
      <el-pagination
        v-model:current-page="currentPage"
        :page-size="limit"
        :total="total"
        layout="prev, pager, next"
        background
        size="small"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    total: number
    page: number
    limit: number
    sizes?: number[]
  }>(),
  {
    sizes: () => [10, 20, 50],
  },
)

const emit = defineEmits<{
  (event: 'update:page', value: number): void
  (event: 'update:limit', value: number): void
}>()

const totalPages = computed(() => Math.max(1, Math.ceil(props.total / props.limit)))

const currentPage = computed({
  get: () => props.page,
  set: (value: number) => emit('update:page', value),
})

const pageLimit = computed({
  get: () => props.limit,
  set: (value: number) => {
    emit('update:limit', value)
    emit('update:page', 1)
  },
})
</script>

<style scoped>
.list-pager {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid #f0f2f1;
}

.pager-summary {
  color: var(--text-3);
  font-size: 12px;
  white-space: nowrap;
}

.pager-controls {
  display: flex;
  align-items: center;
  gap: 10px;
}

.page-size {
  width: 96px;
}

.list-pager :deep(.el-pagination.is-background .btn-prev),
.list-pager :deep(.el-pagination.is-background .btn-next),
.list-pager :deep(.el-pagination.is-background .el-pager li) {
  border-radius: 7px;
  background: var(--bg-page);
}

.list-pager :deep(.el-pagination.is-background .el-pager li.is-active) {
  background: var(--brand);
}

@media (max-width: 720px) {
  .list-pager {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
