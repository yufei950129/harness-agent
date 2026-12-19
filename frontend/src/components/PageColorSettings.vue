<template>
  <el-popover
    placement="right-end"
    :width="304"
    trigger="click"
    :show-arrow="false"
    :offset="12"
    popper-class="hg-page-color-popover"
  >
    <template #reference>
      <button
        class="settings-trigger"
        :class="{ active: pageColor !== DEFAULT_PAGE_COLOR }"
        type="button"
        title="页面设置"
        aria-label="打开页面设置"
      >
        <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
          <path
            d="M12 8.25A3.75 3.75 0 1 0 12 15.75 3.75 3.75 0 0 0 12 8.25Z"
            stroke="currentColor"
            stroke-width="1.7"
          />
          <path
            d="M19.2 13.35a7.8 7.8 0 0 0 .04-2.7l1.68-1.3-1.9-3.3-1.98.8a8 8 0 0 0-2.34-1.35L14.42 3h-3.8l-.28 2.5a8 8 0 0 0-2.34 1.35l-1.98-.8-1.9 3.3 1.68 1.3a7.8 7.8 0 0 0 .04 2.7l-1.72 1.32 1.9 3.3 2.04-.82a8 8 0 0 0 2.28 1.32l.28 2.43h3.8l.28-2.43a8 8 0 0 0 2.28-1.32l2.04.82 1.9-3.3-1.72-1.32Z"
            stroke="currentColor"
            stroke-width="1.7"
            stroke-linecap="round"
            stroke-linejoin="round"
          />
        </svg>
      </button>
    </template>

    <section class="settings-panel">
      <header class="settings-head">
        <span class="settings-kicker">界面</span>
        <h2>页面设置</h2>
        <p>调整页面的背景配色</p>
      </header>

      <div class="settings-section">
        <div class="section-title">
          <span>页面颜色</span>
          <button
            v-if="pageColor !== DEFAULT_PAGE_COLOR"
            type="button"
            class="reset-button"
            @click="setPageColor(DEFAULT_PAGE_COLOR)"
          >
            恢复默认
          </button>
        </div>

        <div class="color-options" role="radiogroup" aria-label="页面颜色">
          <button
            v-for="option in pageColors"
            :key="option.value"
            type="button"
            class="color-option"
            :class="{ active: pageColor === option.value }"
            role="radio"
            :aria-checked="pageColor === option.value"
            :aria-label="`页面颜色：${option.label}`"
            @click="setPageColor(option.value)"
          >
            <span class="color-swatch" :style="{ background: option.color }" aria-hidden="true">
              <svg v-if="pageColor === option.value" viewBox="0 0 16 16" fill="none">
                <path
                  d="m4 8.2 2.5 2.5L12 5.5"
                  stroke="currentColor"
                  stroke-width="1.8"
                  stroke-linecap="round"
                  stroke-linejoin="round"
                />
              </svg>
            </span>
            <span>{{ option.label }}</span>
          </button>
        </div>

        <p class="settings-hint">仅改变页面底色，不影响内容展示与功能。</p>
      </div>

      <div v-if="canManageArchive" class="settings-section chat-data-section">
        <div class="section-title">
          <span>聊天数据</span>
        </div>
        <button type="button" class="archive-entry" @click="emit('open-archive')">
          <span class="archive-entry-icon">
            <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
              <path d="M3.5 6h13v9a1.8 1.8 0 0 1-1.8 1.8H5.3A1.8 1.8 0 0 1 3.5 15V6Z" stroke="currentColor" stroke-width="1.5" />
              <path d="M2.6 2.8h14.8v3.4H2.6zM7.4 9.3h5.2" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </span>
          <span class="archive-entry-copy">
            <strong>已归档聊天</strong>
            <small>{{ archivedCount ? `${archivedCount} 个会话` : '暂无归档会话' }}</small>
          </span>
          <span class="archive-entry-arrow" aria-hidden="true">›</span>
        </button>
      </div>

      <footer class="settings-foot">
        <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
          <path
            d="M5 10.2 8.3 13.5 15 6.8"
            stroke="currentColor"
            stroke-width="1.7"
            stroke-linecap="round"
            stroke-linejoin="round"
          />
        </svg>
        设置已保存在此设备
      </footer>
    </section>
  </el-popover>
</template>

<script setup lang="ts">
import { DEFAULT_PAGE_COLOR, usePageColorSettings } from '@/composables/pageColor'

defineProps<{
  archivedCount: number
  canManageArchive: boolean
}>()

const emit = defineEmits<{
  (event: 'open-archive'): void
}>()

const { pageColor, pageColors, setPageColor } = usePageColorSettings()
</script>

<style scoped>
.settings-trigger {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 30px;
  height: 30px;
  flex: none;
  padding: 0;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--text-3);
  cursor: pointer;
  transition:
    background 150ms ease,
    color 150ms ease,
    transform 150ms ease;
}

.settings-trigger svg {
  width: 18px;
  height: 18px;
}

.settings-trigger:hover {
  background: #e8eaee;
  color: var(--text-1);
}

.settings-trigger:active {
  transform: scale(0.95);
}

.settings-trigger:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: 2px;
}

.settings-trigger.active {
  color: var(--brand);
}

.settings-panel {
  overflow: hidden;
  border-radius: 14px;
  color: var(--text-1);
  font-family: var(--hg-font);
}

.settings-head {
  padding: 18px 18px 15px;
  border-bottom: 1px solid var(--line-soft);
  background:
    radial-gradient(circle at 92% 0%, rgba(20, 184, 166, 0.13), transparent 42%),
    #fff;
}

.settings-kicker {
  display: block;
  margin-bottom: 4px;
  color: var(--brand);
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.12em;
}

.settings-head h2 {
  margin: 0;
  font-size: 16px;
  font-weight: 650;
  letter-spacing: -0.015em;
}

.settings-head p {
  margin: 4px 0 0;
  color: var(--text-2);
  font-size: 12px;
}

.settings-section {
  padding: 16px 18px 17px;
}

.section-title {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  color: var(--text-2);
  font-size: 12px;
  font-weight: 600;
}

.reset-button {
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--brand);
  font: inherit;
  font-weight: 500;
  cursor: pointer;
}

.reset-button:hover {
  color: var(--brand-hover);
  text-decoration: underline;
  text-underline-offset: 2px;
}

.color-options {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
}

.color-option {
  display: flex;
  min-width: 0;
  flex-direction: column;
  align-items: center;
  gap: 7px;
  padding: 9px 6px 8px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: #fff;
  color: var(--text-2);
  font: inherit;
  font-size: 11.5px;
  line-height: 1.2;
  cursor: pointer;
  transition:
    border-color 150ms ease,
    background 150ms ease,
    color 150ms ease,
    transform 150ms ease;
}

.color-option:hover {
  border-color: #cbd5d3;
  background: #f8fbfa;
  color: var(--text-1);
}

.color-option:active {
  transform: scale(0.98);
}

.color-option:focus-visible {
  outline: 2px solid var(--brand);
  outline-offset: 2px;
}

.color-option.active {
  border-color: var(--brand);
  background: var(--brand-tint);
  color: var(--brand);
  box-shadow: 0 0 0 1px var(--brand) inset;
}

.color-swatch {
  display: grid;
  width: 38px;
  height: 30px;
  place-items: center;
  border: 1px solid rgba(15, 20, 25, 0.08);
  border-radius: 7px;
  box-shadow: 0 1px 2px rgba(15, 20, 25, 0.04) inset;
  color: var(--brand);
}

.color-swatch svg {
  width: 16px;
  height: 16px;
  padding: 2px;
  border-radius: 100px;
  background: rgba(255, 255, 255, 0.9);
  box-shadow: 0 1px 3px rgba(15, 20, 25, 0.12);
}

.settings-hint {
  margin: 12px 0 0;
  color: var(--text-3);
  font-size: 11px;
  line-height: 1.55;
}

.chat-data-section {
  border-top: 1px solid var(--line-soft);
}

.archive-entry {
  display: flex;
  width: 100%;
  align-items: center;
  gap: 10px;
  padding: 10px 11px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: #fff;
  color: var(--text-1);
  font: inherit;
  text-align: left;
  cursor: pointer;
}

.archive-entry:hover {
  border-color: #cbd5d3;
  background: #f8fbfa;
}

.archive-entry-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  flex: none;
  border-radius: 8px;
  background: var(--brand-tint);
  color: var(--brand);
}

.archive-entry-icon svg {
  width: 17px;
  height: 17px;
}

.archive-entry-copy {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  gap: 2px;
}

.archive-entry-copy strong {
  font-size: 12.5px;
  font-weight: 600;
}

.archive-entry-copy small {
  color: var(--text-3);
  font-size: 10.5px;
}

.archive-entry-arrow {
  color: var(--text-3);
  font-size: 18px;
}

.settings-foot {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 10px 18px 11px;
  border-top: 1px solid var(--line-soft);
  background: #fafbfc;
  color: var(--text-3);
  font-size: 10.5px;
}

.settings-foot svg {
  width: 14px;
  height: 14px;
  color: var(--brand);
}

:global(.hg-page-color-popover.el-popover.el-popper) {
  overflow: hidden;
  padding: 0;
  border: 1px solid var(--line);
  border-radius: 14px;
  box-shadow:
    0 16px 42px rgba(15, 20, 25, 0.13),
    0 2px 8px rgba(15, 20, 25, 0.06);
}
</style>
