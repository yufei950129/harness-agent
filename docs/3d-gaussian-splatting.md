# 3D 高斯泼溅（3DGS）实景空间

> 当前线上版本暂不开放 3DGS：`HARNESS_3DGS_TRAINING_ENABLED=false`，且未向任何角色分配 3DGS 菜单权限。以下内容仅用于本地开发或后续开放时参考。

项目集成 World Labs Spark 作为浏览器端 3D 高斯泼溅渲染器，并复用 MinIO、PostgreSQL 与现有 RBAC 权限体系，提供场景上传、发布、查看与智能体/数字人配置绑定能力。本机还可以直接上传一段环绕视频，通过 FFmpeg + COLMAP + gsplat 自动生成 SPLAT 草稿场景。

## 调用链

1. 管理员在“运维管理 → 3D场景管理”上传训练好的 3DGS 资源，文件写入 MinIO。
2. PostgreSQL 保存场景名称、描述、格式、对象键、绑定关系、相机配置和发布状态。
3. 场景发布后，业务用户从“3D实景空间”列表打开查看页。
4. 浏览器携带现有 JWT 通过鉴权接口读取场景资源流，后端校验 `gaussian-scene:view` 后从 MinIO 返回内容。
5. Spark 使用 Three.js WebGL2 渲染，支持鼠标旋转、缩放、平移和自动包围盒居中。

## 支持格式

| 格式 | 说明 |
| --- | --- |
| PLY | INRIA 3DGS 或兼容压缩 PLY，通用性最好、文件通常较大 |
| SPZ | 压缩传输格式，适合 Web 和移动端分发，优先推荐 |
| SPLAT | 标准二进制 splat 文件 |
| KSPLAT | 兼容已有 KSPLAT 资产 |

直接上传的 3DGS 资产默认上限 300 MB，生成源视频默认上限 500 MB。可通过 `HARNESS_MAX_UPLOAD_SIZE` 调整 Spring Multipart 限制，并同步调整 Nginx `client_max_body_size`。列表会展示文件格式与体积，帮助管理员选择轻量资源。

## 单视频生成 3D 空间

“3D场景管理”提供“视频生成 3D 场景”入口，任务由本机单线程队列串行执行：

1. 上传 MP4、MOV、MKV、WEBM 或 M4V 视频到 MinIO，创建持久化任务。
2. FFmpeg 按场景时长抽帧，默认最多保留 80 张；使用拉普拉斯方差过滤模糊画面。
3. COLMAP 在 CPU 上执行特征提取、连续帧匹配、增量式 SfM 和去畸变；顺序匹配不足时自动尝试全局匹配。
4. 位姿注册率低于默认 25% 时任务失败，并返回重拍建议。
5. 训练前自动暂停本地 OpenTalking 与 Fun-ASR，释放 RTX 4060 的 8GB 显存；训练结束后自动启动两个服务。
6. `gsplat 1.5.3` 使用 MCMC 策略训练，默认 1200 步，最多 80,000 个高斯、30,000 个初始稀疏点。
7. 导出 `SPLAT` 到 MinIO，自动创建一个草稿场景，管理员预览确认后再发布。

训练配置位于 `harness.gaussian-scene.training`，可通过 `HARNESS_3DGS_*` 环境变量调整分辨率、步数、高斯上限、是否独占 GPU 以及服务启停脚本。实时数字人和语音识别在生成期间会短暂不可用。

### 拍摄要求

- 围绕一个静态物体、房间或门店缓慢移动一周，保持 60% 以上画面重叠。
- 保持焦距不变，避免快速晃动、明显运动模糊和突然变焦。
- 避免大量走动的人、车辆、透明玻璃、镜面与纯白无纹理表面。
- 推荐 15–90 秒、1080p 以内；长视频会自动抽帧但细节和训练时间也会增加。
- 结果受视频覆盖范围限制。只拍正面时无法生成完整的背面空间。

## 管理流程

1. 使用离线工具完成多视角采集、相机位姿估计、3DGS 训练和压缩。
2. 在“3D场景管理”填写场景信息并上传文件，创建后默认为草稿。
3. 可绑定自定义智能体 ID、数字人配置 ID，并可设置初始相机 JSON，例如：

```json
{"position":[2,1,3],"lookAt":[0,0,0]}
```

4. 点击“查看”验证场景；确认无误后发布。
5. 业务用户在“3D实景空间”中打开已发布场景。

资源替换会生成新的 MinIO 对象并更新数据库引用，成功后清理旧对象。删除场景会删除元数据并尝试清理 MinIO 对象。

## 权限

权限按查看、上传、编辑、发布和删除独立控制：

| 权限 | 用途 |
| --- | --- |
| `gaussian-scene:list` | 查看已发布场景列表 |
| `gaussian-scene:view` | 打开场景并读取 3DGS 资源 |
| `system:gaussian-scene:list` | 运维场景管理列表与草稿预览 |
| `system:gaussian-scene:add` | 新增场景 |
| `system:gaussian-scene:asset:upload` | 上传或替换 3DGS 资源 |
| `system:gaussian-scene:edit` | 编辑场景元数据 |
| `system:gaussian-scene:publish` | 发布或撤回场景 |
| `system:gaussian-scene:remove` | 删除场景 |

后端创建场景同时校验新增和上传权限，替换资源同时校验编辑和上传权限，避免把上传能力包含在统一管理权限中。

## 前端实现

- `frontend/src/api/gaussianScene.ts`：场景管理与业务访问接口。
- `frontend/src/components/GaussianSceneViewport.vue`：Three.js + Spark 渲染、加载进度、包围盒居中和相机控制。
- `frontend/src/views/GaussianSceneAdminView.vue`：运维上传、编辑、替换、发布和删除。
- `frontend/src/views/GaussianScenesView.vue`：已发布场景列表。
- `frontend/src/views/GaussianSceneViewer.vue`：业务查看和管理员草稿预览。
- `services/3dgs-pipeline/process_video.py`：视频抽帧、清晰度筛选与 COLMAP。
- `services/3dgs-pipeline/train_gsplat.py`：gsplat 训练与 SPLAT 导出。

Spark 依赖仅在查看页路由懒加载，不会把渲染器打入登录页和普通聊天首包。

## 接口

管理接口位于 `/api/system/gaussian-scenes`：

- `GET /`：场景列表，支持 `keyword`。
- `POST /`：`multipart/form-data` 上传场景。
- `PUT /{id}`：更新元数据。
- `PUT /{id}/asset`：替换 3DGS 文件。
- `PUT /{id}/publish`：发布或撤回。
- `DELETE /{id}`：删除。
- `GET /{id}/asset`：管理员预览草稿资源。
- `POST /jobs`：上传视频并提交异步生成任务。
- `GET /jobs`、`GET /jobs/{id}`：查询进度、阶段和错误信息。
- `POST /jobs/{id}/cancel`：取消排队或运行中的任务。

业务接口位于 `/api/gaussian-scenes`：

- `GET /`：只返回已发布且启用的场景。
- `GET /{id}`：返回单个已发布场景。
- `GET /{id}/asset`：鉴权读取 MinIO 对象流。

## 当前边界

- 视频生成在本机 GPU 训练节点执行，线上服务器如果只有 2核2G/4核4G 不应直接运行该训练任务；需要外接训练节点或独立 GPU 服务器。
- 当前输出格式为 SPLAT，暂未自动压缩成 SPZ；可后续增加压缩步骤。
- 当前版本提供静态场景浏览和数字人/智能体绑定信息，热点点击、多人同步和 WebXR 空间交互留待后续阶段。
- 3DGS 资产与生成视频保存在 MinIO，不要把大文件提交到 Git。
