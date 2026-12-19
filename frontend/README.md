# Harness Agent 前端

基于 Vue 3 + TypeScript 的前端基础框架。

## 技术栈

- **构建**：Vite 6
- **框架**：Vue 3（`<script setup>` + TypeScript）
- **路由**：Vue Router 4
- **状态管理**：Pinia 3
- **HTTP**：Axios（封装于 `src/api/request.ts`，自动解包 `data`）
- **UI**：Element Plus + `@element-plus/icons-vue`

## 目录结构

```
frontend/
├── src/
│   ├── api/          # 接口请求封装（request.ts + 业务接口）
│   ├── assets/       # 静态资源与全局样式
│   ├── components/   # 通用组件
│   ├── router/       # 路由配置
│   ├── stores/       # Pinia 状态
│   ├── types/        # 全局类型定义
│   ├── utils/        # 工具函数
│   ├── views/        # 页面
│   ├── App.vue
│   └── main.ts
├── .env.development  # 开发环境变量
├── .env.production   # 生产环境变量
└── vite.config.ts    # Vite 配置（含 /api 代理）
```

## 快速开始

```bash
cd frontend
npm install
npm run dev
```

开发服务器默认运行在 http://localhost:5173 ，并将 `/api` 代理到
Spring Boot 后端（http://localhost:8080 ）。

## 常用命令

| 命令              | 说明                     |
| ----------------- | ------------------------ |
| `npm run dev`     | 启动开发服务器（热更新） |
| `npm run build`   | 类型检查 + 生产构建      |
| `npm run preview` | 预览生产构建产物         |
| `npm run type-check` | 仅执行 TypeScript 类型检查 |
