import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: () => import('@/views/LoginView.vue'),
    meta: { title: '登录', public: true },
  },
  {
    path: '/register',
    redirect: '/login',
  },
  {
    path: '/architecture',
    name: 'architecture',
    component: () => import('@/views/ArchitectureView.vue'),
    meta: { title: '系统架构图', public: true },
  },
  {
    path: '/',
    name: 'home',
    component: () => import('@/views/ChatView.vue'),
    meta: { title: '对话' },
  },
  {
    path: '/my-digital-human',
    name: 'my-digital-human',
    component: () => import('@/views/MyDigitalHumanView.vue'),
    meta: { title: '我的数字人' },
  },
  {
    path: '/gaussian-scenes',
    name: 'gaussian-scenes',
    component: () => import('@/views/GaussianScenesView.vue'),
    meta: { title: '3D实景空间' },
  },
  {
    path: '/gaussian-scenes/:id',
    name: 'gaussian-scene-viewer',
    component: () => import('@/views/GaussianSceneViewer.vue'),
    meta: { title: '3D实景空间' },
  },
  {
    path: '/trajectory',
    name: 'trajectory',
    component: () => import('@/views/TrajectoryView.vue'),
    meta: { title: '轨迹' },
  },
  {
    path: '/history',
    name: 'history',
    component: () => import('@/views/HistoryView.vue'),
    meta: { title: '历史会话' },
  },
  {
    path: '/tasks',
    name: 'tasks',
    component: () => import('@/views/TasksView.vue'),
    meta: { title: '定时任务' },
  },
  {
    path: '/skills',
    name: 'skills',
    component: () => import('@/views/SkillsView.vue'),
    meta: { title: '技能' },
  },
  {
    path: '/mcp',
    name: 'mcp',
    component: () => import('@/views/McpView.vue'),
    meta: { title: 'MCP 服务' },
  },
  {
    path: '/agents',
    name: 'agents',
    component: () => import('@/views/CustomAgentsView.vue'),
    meta: { title: '自定义智能体' },
  },
  {
    path: '/system-prompt',
    name: 'system-prompt',
    component: () => import('@/views/SystemPromptView.vue'),
    meta: { title: '系统提示词' },
  },
  {
    path: '/knowledge-bases',
    name: 'knowledge-bases',
    component: () => import('@/views/KnowledgeBaseView.vue'),
    meta: { title: '知识库' },
  },
  {
    path: '/my-documents',
    name: 'my-documents',
    component: () => import('@/views/MyDocumentsView.vue'),
    meta: { title: '我的文档' },
  },
  {
    path: '/my-documents/:id',
    name: 'my-document-detail',
    component: () => import('@/views/MyDocumentDetailView.vue'),
    meta: { title: '文档详情' },
  },
  {
    path: '/system/menus',
    name: 'system-menus',
    component: () => import('@/views/SystemMenusView.vue'),
    meta: { title: '菜单管理' },
  },
  {
    path: '/system/roles',
    name: 'system-roles',
    component: () => import('@/views/SystemRolesView.vue'),
    meta: { title: '系统角色' },
  },
  {
    path: '/system/users',
    name: 'system-users',
    component: () => import('@/views/SystemUsersView.vue'),
    meta: { title: '系统用户' },
  },
  {
    path: '/system/depts',
    name: 'system-depts',
    component: () => import('@/views/SystemDeptsView.vue'),
    meta: { title: '部门关系' },
  },
  {
    path: '/system/model',
    name: 'system-model',
    component: () => import('@/views/ModelConfigView.vue'),
    meta: { title: '模型配置' },
  },
  {
    path: '/system/access-codes',
    name: 'system-access-codes',
    component: () => import('@/views/AccessCodesView.vue'),
    meta: { title: '授权码管理' },
  },
  {
    path: '/system/digital-humans',
    name: 'system-digital-humans',
    component: () => import('@/views/DigitalHumanView.vue'),
    meta: { title: '数字人管理' },
  },
  {
    path: '/system/gaussian-scenes',
    name: 'system-gaussian-scenes',
    component: () => import('@/views/GaussianSceneAdminView.vue'),
    meta: { title: '3D场景管理' },
  },
  {
    path: '/system/gaussian-scenes/:id/preview',
    name: 'system-gaussian-scene-preview',
    component: () => import('@/views/GaussianSceneViewer.vue'),
    meta: { title: '3D场景预览', gaussianAdmin: true },
  },
  {
    path: '/durable',
    name: 'durable',
    component: () => import('@/views/DurableView.vue'),
    meta: { title: '执行排查' },
  },
  {
    path: '/about',
    name: 'about',
    component: () => import('@/views/AboutView.vue'),
    meta: { title: '关于' },
  },
]

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
})

router.beforeEach((to) => {
  const token = localStorage.getItem('token')
  if (!to.meta.public && !token) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  if (to.meta.public && token && to.path === '/login') {
    return { path: '/' }
  }
  const base = 'Harness Agent'
  document.title = to.meta.title ? `${to.meta.title} · ${base}` : base
})

export default router
