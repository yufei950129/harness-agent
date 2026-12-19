<template>
  <div class="list-search-bar">
    <div class="list-search-fields">
      <slot />
    </div>
    <div class="list-search-actions">
      <el-button type="primary" :icon="Search" :loading="loading" @click="$emit('search')">
        搜索
      </el-button>
      <el-button :icon="RefreshLeft" :disabled="loading" @click="$emit('reset')">
        重置
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { RefreshLeft, Search } from '@element-plus/icons-vue'

withDefaults(defineProps<{ loading?: boolean }>(), { loading: false })
defineEmits<{
  (event: 'search'): void
  (event: 'reset'): void
}>()
</script>

<style scoped>
.list-search-bar {
  display: flex;
  min-width: 0;
  flex: 1;
  align-items: flex-end;
  gap: 14px;
  flex-wrap: wrap;
}

.list-search-fields {
  display: flex;
  min-width: 0;
  align-items: flex-end;
  gap: 14px;
  flex-wrap: wrap;
}

.list-search-actions {
  display: flex;
  flex: none;
  align-items: center;
  gap: 8px;
}

.list-search-actions :deep(.el-button + .el-button) {
  margin-left: 0;
}

:slotted(.list-query-field) {
  display: flex;
  max-width: 100%;
  flex-direction: column;
  gap: 6px;
  color: var(--text-2);
  font-size: 11.5px;
  font-weight: 500;
}

:slotted(.list-query-select) {
  width: 220px;
  max-width: 100%;
}

:slotted(.list-query-input) {
  width: 260px;
  max-width: 100%;
}

@media (max-width: 720px) {
  .list-search-bar,
  .list-search-fields {
    width: 100%;
  }

  .list-search-actions {
    width: 100%;
  }

  :slotted(.list-query-field) {
    width: 100%;
  }

  :slotted(.list-query-select),
  :slotted(.list-query-input) {
    width: 100%;
  }
}
</style>
