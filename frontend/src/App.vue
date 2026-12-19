<template>
  <div class="app hg" :class="themeClass" :style="themeVars">
    <AppSidebar v-if="showSidebar" />
    <NewChatDialog v-if="auth.token" />
    <main class="content">
      <router-view />
    </main>
    <MiniCompanionWidget v-if="showSidebar" />
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import AppSidebar from '@/components/AppSidebar.vue'
import MiniCompanionWidget from '@/components/MiniCompanionWidget.vue'
import NewChatDialog from '@/components/NewChatDialog.vue'
import { useAuthStore } from '@/stores/auth'
import { usePageColorSettings } from '@/composables/pageColor'

const route = useRoute()
const auth = useAuthStore()
const { themeClass, themeVars } = usePageColorSettings()

const showSidebar = computed(
  () => !!auth.token && route.path !== '/login' && route.path !== '/architecture',
)
</script>

<style scoped>
.app {
  height: 100%;
  display: flex;
  background: var(--bg-page, #f9f9fb);
  color: var(--text-1);
  transition: background-color 260ms ease, color 260ms ease;
}
.content {
  flex: 1;
  min-width: 0;
  height: 100%;
  overflow: auto;
  padding: 20px;
  background: var(--bg-page);
  box-sizing: border-box;
  transition: background-color 260ms ease;
}
</style>
