<template>
  <div class="hg-view skill-page">
    <header class="page-head">
      <div>
        <h1>技能中心</h1>
        <p>管理技能来源、启用状态与仓库配置</p>
      </div>
      <div class="head-actions">
        <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      </div>
    </header>

    <section class="stats">
      <div class="stat">
        <div class="stat-label">技能总数</div>
        <div class="stat-value">{{ skills.length }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">已启用技能</div>
        <div class="stat-value primary">{{ enabledCount }} / {{ skills.length }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">技能仓库</div>
        <div class="stat-value">{{ repos.length }}</div>
      </div>
    </section>

    <section class="card skill-panel">
      <div class="skill-toolbar">
        <ListSearchBar :loading="loading" @search="searchFilters" @reset="resetFilters">
          <label class="list-query-field">
            <span>技能仓库</span>
            <el-select v-model="repoFilter" class="list-query-select">
              <el-option :value="0" label="全部仓库" />
              <el-option
                v-for="repo in repos"
                :key="repo.id"
                :value="repo.id"
                :label="repoOptionLabel(repo)"
              />
            </el-select>
          </label>
          <label class="list-query-field">
            <span>技能</span>
            <el-input
              v-model="keyword"
              class="list-query-input"
              :prefix-icon="Search"
              clearable
              placeholder="搜索技能名称或描述"
              @keyup.enter="searchFilters"
            />
          </label>
        </ListSearchBar>
        <div class="skill-toolbar-actions">
          <el-button
            v-if="auth.hasPermi('skill:add')"
            type="primary"
            :icon="EditPen"
            @click="openCreateSkill"
          >
            手动创建
          </el-button>
          <el-button
            v-if="
              auth.hasPermi('skill:repo:add') || auth.hasPermi('skill:repo:remove')
            "
            :icon="FolderOpened"
            @click="openRepositories"
          >
            仓库管理
          </el-button>
        </div>
      </div>

      <div class="skill-list-head">
        <div class="skill-list-title">技能</div>
        <div class="skill-list-count">{{ filteredSkills.length }} 个</div>
      </div>

      <div v-if="pagedSkills.length" class="skill-table">
        <div class="skill-row skill-row-head">
          <span>技能名称</span>
          <span>描述</span>
          <span>来源仓库</span>
          <span>应用范围</span>
          <span>启用</span>
          <span>操作</span>
        </div>
        <div v-for="skill in pagedSkills" :key="skill.name" class="skill-row">
          <span class="skill-name" :title="skill.name">{{ skill.name }}</span>
          <span class="skill-desc" :title="skill.description">{{ skill.description || '暂无描述' }}</span>
          <span class="skill-source" :title="skill.source">{{ skill.source || repoOptionLabelById(skill.repoId) }}</span>
          <span class="skill-default">
            <el-tooltip
              :content="
                skill.defaultAvailable
                  ? '普通对话会自动加载此技能'
                  : '仅显式选择此技能的自定义智能体可以使用'
              "
              placement="top"
            >
              <el-switch
                :model-value="skill.defaultAvailable"
                :disabled="!auth.hasPermi('skill:edit')"
                :loading="togglingDefaultSkill === skill.name"
                size="small"
                @change="onSkillDefaultChange(skill, $event)"
              />
            </el-tooltip>
          </span>
          <span class="skill-enabled">
            <el-switch
              :model-value="skill.enabled"
              :disabled="!auth.hasPermi('skill:enabled')"
              :loading="togglingSkill === skill.name"
              @change="onSkillEnabledChange(skill, $event)"
            />
          </span>
          <div class="skill-actions">
            <el-button
              v-if="auth.hasPermi('skill:query')"
              link
              type="primary"
              @click="openSkillView(skill)"
            >
              查看
            </el-button>
            <template v-if="skill.manual">
              <el-button
                v-if="auth.hasPermi('skill:edit')"
                link
                @click="openSkillEdit(skill)"
              >
                修改
              </el-button>
              <el-button
                v-if="auth.hasPermi('skill:remove')"
                link
                type="danger"
                :loading="deletingSkill === skill.name"
                @click="removeSkill(skill)"
              >
                删除
              </el-button>
            </template>
            <span v-else class="repo-readonly">仓库只读</span>
          </div>
        </div>
      </div>
      <div v-else class="skill-empty">
        <el-icon><MagicStick /></el-icon>
        <span>{{ appliedKeyword || appliedRepoFilter ? '没有符合条件的技能' : '还没有可用的技能' }}</span>
      </div>

      <ListPager
        v-if="filteredSkills.length"
        v-model:page="page"
        v-model:limit="pageSize"
        :total="filteredSkills.length"
      />
    </section>

    <el-dialog v-model="repoDialogVisible" title="技能仓库管理" width="560px" append-to-body>
      <div class="repo-dialog">
        <div class="repo-form">
          <div class="repo-form-grid">
            <label class="filter-field">
              <span>仓库类型</span>
              <el-select v-model="form.type">
                <el-option v-for="t in types" :key="t.id" :label="t.label" :value="t.id" />
              </el-select>
            </label>
            <label class="filter-field repo-location-field">
              <span>位置</span>
              <el-input v-model="form.location" class="mono-input" :placeholder="locationPlaceholder" />
            </label>
          </div>
          <el-button
            v-if="auth.hasPermi('skill:repo:add')"
            type="primary"
            :loading="adding"
            @click="doAdd"
          >
            添加仓库
          </el-button>
        </div>

        <div class="repo-list-head">
          <span>已添加仓库</span>
          <span>{{ repos.length }} 个</span>
        </div>
        <div v-if="repos.length" class="repo-list">
          <div v-for="repo in repos" :key="repo.id" class="repo-row">
            <span class="repo-type">{{ typeLabel(repo.type) }}</span>
            <span class="repo-location" :title="repo.location">{{ repo.location }}</span>
            <span v-if="repo.error" class="repo-error" :title="repo.error">异常</span>
            <el-button
              v-if="auth.hasPermi('skill:repo:remove')"
              link
              type="danger"
              @click="doDelete(repo)"
            >
              移除
            </el-button>
          </div>
        </div>
        <div v-else class="repo-empty">还没有技能仓库，请在上方添加。</div>
      </div>
      <template #footer>
        <el-button type="primary" @click="repoDialogVisible = false">完成</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="createVisible"
      :title="editingSkill ? '修改技能' : '手动创建技能'"
      width="760px"
      class="skill-create-dialog"
      append-to-body
    >
      <div class="skill-create-form">
        <label class="filter-field">
          <span>{{ editingSkill ? '技能名称 · 不可修改' : '技能名称 *' }}</span>
          <el-input
            v-model="skillForm.name"
            :disabled="Boolean(editingSkill)"
            placeholder="例如：pdf-report"
            @blur="normalizeName"
          />
          <span class="field-hint">仅支持小写字母、数字和短横线，长度不超过 64 个字符</span>
        </label>

        <label class="filter-field">
          <span>描述 *</span>
          <el-input
            v-model="skillForm.description"
            placeholder="描述这个技能解决什么问题、适合在什么场景使用"
          />
        </label>

        <label class="filter-field">
          <span>版本提交说明 · 可选</span>
          <el-input
            v-model="skillForm.versionNote"
            type="textarea"
            :rows="3"
            resize="none"
            placeholder="例如：首次创建技能"
          />
          <span class="field-hint">仅用于记录本次创建说明，不影响技能执行内容</span>
        </label>

        <div class="skill-md-field">
          <div class="skill-md-head">
            <div>
              <span>SKILL.md *</span>
              <span class="skill-md-sub">Agent 加载技能时会注入完整内容</span>
            </div>
            <el-button link type="primary" @click="insertSkillTemplate">
              插入模板
            </el-button>
          </div>
          <el-input
            v-model="skillForm.content"
            class="skill-md-editor"
            type="textarea"
            :rows="16"
            resize="vertical"
            spellcheck="false"
            placeholder="输入完整的 SKILL.md 内容，可包含 frontmatter、说明、步骤和示例"
          />
          <div class="skill-md-tip">
            推荐使用 Markdown 编写，可以直接粘贴包含 frontmatter 的完整 SKILL.md。
          </div>
        </div>

        <div class="skill-resource-field">
          <div class="skill-md-head">
            <div>
              <span>附件资源 · 可选</span>
              <span class="skill-md-sub">支持 scripts、references、assets 等目录结构</span>
            </div>
            <div class="skill-resource-actions">
              <el-button link type="primary" @click="resourceFileInput?.click()">
                添加文件
              </el-button>
              <el-button link type="primary" @click="resourceFolderInput?.click()">
                添加文件夹
              </el-button>
            </div>
          </div>
          <input
            ref="resourceFileInput"
            class="skill-resource-input"
            type="file"
            multiple
            @change="onResourceFilesSelected($event, false)"
          />
          <input
            ref="resourceFolderInput"
            class="skill-resource-input"
            type="file"
            multiple
            webkitdirectory
            @change="onResourceFilesSelected($event, true)"
          />
          <div v-if="resourceRows.length" class="skill-resource-list">
            <div v-for="resource in resourceRows" :key="resource.path" class="skill-resource-row">
              <span class="skill-resource-type">{{ resource.binary ? 'BIN' : 'TXT' }}</span>
              <span class="skill-resource-path" :title="resource.path">{{ resource.path }}</span>
              <span class="skill-resource-size">{{ formatBytes(resource.sizeBytes) }}</span>
              <button
                type="button"
                class="skill-resource-remove"
                title="移除附件"
                @click="removeSkillResource(resource)"
              >
                ×
              </button>
            </div>
          </div>
          <div v-else class="skill-resource-empty">
            尚未添加附件。选择文件夹时会保留 scripts/、references/、assets/ 等相对目录。
          </div>
          <div class="skill-md-tip">
            单个技能附件最多 200 个、总大小不超过 15MB；隐藏文件和 SKILL.md 不会作为附件保存。
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button
          v-if="
            editingSkill
              ? auth.hasPermi('skill:edit')
              : auth.hasPermi('skill:add')
          "
          type="primary"
          :loading="creating"
          @click="doCreateSkill"
        >
          {{ editingSkill ? '保存修改' : '创建技能' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="viewVisible"
      :title="viewSkill ? `技能详情 · ${viewSkill.name}` : '技能详情'"
      width="760px"
      class="skill-view-dialog"
      append-to-body
    >
      <div v-if="viewLoading" class="skill-view-loading">
        <span class="skill-view-pulse"></span>
        正在读取 SKILL.md…
      </div>
      <div v-else-if="viewSkill" class="skill-view">
        <div class="skill-view-summary">
          <div class="skill-view-item">
            <span>技能名称</span>
            <strong>{{ viewSkill.name }}</strong>
          </div>
          <div class="skill-view-item">
            <span>来源</span>
            <strong>{{ viewSkill.source }}</strong>
          </div>
          <div class="skill-view-item">
            <span>应用范围</span>
            <strong :class="{ 'is-on': viewSkill.defaultAvailable }">
              {{ viewSkill.defaultAvailable ? '默认对话' : '仅自定义智能体' }}
            </strong>
          </div>
          <div class="skill-view-item">
            <span>状态</span>
            <strong :class="{ 'is-on': viewSkill.enabled }">
              {{ viewSkill.enabled ? '已启用' : '已禁用' }}
            </strong>
          </div>
        </div>
        <div class="skill-view-desc">{{ viewSkill.description }}</div>
        <div v-if="viewSkill.versionNote" class="skill-view-note">
          版本说明：{{ viewSkill.versionNote }}
        </div>
        <div v-if="viewSkill.resources?.length" class="skill-view-resource-block">
          <div class="skill-view-resource-title">
            附件资源
            <span>{{ viewSkill.resources.length }}</span>
          </div>
          <div class="skill-view-resource-list">
            <div
              v-for="resource in viewSkill.resources"
              :key="resource.path"
              class="skill-view-resource-row"
            >
              <span class="skill-resource-type">{{ resource.binary ? 'BIN' : 'TXT' }}</span>
              <span>{{ resource.path }}</span>
              <span>{{ formatBytes(resource.sizeBytes) }}</span>
            </div>
          </div>
        </div>
        <pre class="skill-view-content">{{ viewSkill.content }}</pre>
      </div>
      <template #footer>
        <el-button @click="viewVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { EditPen, FolderOpened, MagicStick, Refresh, Search } from '@element-plus/icons-vue'
import ListPager from '@/components/ListPager.vue'
import ListSearchBar from '@/components/ListSearchBar.vue'
import { useAuthStore } from '@/stores/auth'
import {
  addRepository,
  createManualSkill,
  deleteManualSkill,
  deleteRepository,
  getSkillDetail,
  listRepositories,
  listSkills,
  listSkillTypes,
  setSkillDefault,
  setSkillEnabled,
  updateManualSkill,
  type Skill,
  type SkillDetail,
  type SkillResourceInfo,
  type SkillResourceInput,
  type SkillRepository,
  type SkillType,
} from '@/api/skill'

const auth = useAuthStore()
const types = ref<SkillType[]>([])
const repos = ref<SkillRepository[]>([])
const skills = ref<Skill[]>([])
const loading = ref(false)
const adding = ref(false)
const creating = ref(false)
const togglingSkill = ref('')
const togglingDefaultSkill = ref('')
const deletingSkill = ref('')
const keyword = ref('')
const repoFilter = ref(0)
const appliedKeyword = ref('')
const appliedRepoFilter = ref(0)
const page = ref(1)
const pageSize = ref(10)
const repoDialogVisible = ref(false)
const createVisible = ref(false)
const editingSkill = ref<Skill | null>(null)
const viewVisible = ref(false)
const viewLoading = ref(false)
const viewSkill = ref<SkillDetail | null>(null)

const form = reactive({ type: 'filesystem', location: '' })
const skillForm = reactive({
  name: '',
  description: '',
  versionNote: '',
  content: '',
})
interface EditableSkillResource extends SkillResourceInput {
  sizeBytes: number
  existing?: boolean
}
const resourceFileInput = ref<HTMLInputElement>()
const resourceFolderInput = ref<HTMLInputElement>()
const existingResources = ref<SkillResourceInfo[]>([])
const newResources = ref<EditableSkillResource[]>([])
const removedResources = ref<string[]>([])
const resourceRows = computed(() => {
  const newPaths = new Set(newResources.value.map((resource) => resource.path))
  const existing = existingResources.value
    .filter(
      (resource) =>
        !removedResources.value.includes(resource.path) && !newPaths.has(resource.path),
    )
    .map<EditableSkillResource>((resource) => ({
      path: resource.path,
      content: '',
      binary: resource.binary,
      sizeBytes: resource.sizeBytes,
      existing: true,
    }))
  return [...existing, ...newResources.value]
})

const enabledCount = computed(() => skills.value.filter((skill) => skill.enabled).length)

const filteredSkills = computed(() => {
  const query = appliedKeyword.value.trim().toLocaleLowerCase()
  return skills.value.filter((skill) => {
    if (appliedRepoFilter.value && skill.repoId !== appliedRepoFilter.value) return false
    if (!query) return true
    return (
      skill.name.toLocaleLowerCase().includes(query) ||
      (skill.description ?? '').toLocaleLowerCase().includes(query)
    )
  })
})

const pagedSkills = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredSkills.value.slice(start, start + pageSize.value)
})

const locationPlaceholder = computed(() => {
  switch (form.type) {
    case 'filesystem':
      return 'D:\\skills'
    case 'classpath':
      return 'skills'
    case 'git':
      return 'https://github.com/owner/repo'
    case 'mysql':
      return '需在 application.yml 配置 skill.mysql.*'
    default:
      return ''
  }
})

function typeLabel(id: string) {
  return types.value.find((type) => type.id === id)?.label ?? id
}

function repoOptionLabel(repo: SkillRepository) {
  const location = repo.location.length > 42 ? `${repo.location.slice(0, 42)}…` : repo.location
  const status = repo.error
    ? ' · 同步异常'
    : repo.skillCount !== undefined
      ? ` · ${repo.skillCount} 个技能`
      : ''
  return `${typeLabel(repo.type)} · ${location}${status}`
}

function repoOptionLabelById(repoId: number) {
  const repo = repos.value.find((item) => item.id === repoId)
  return repo ? repoOptionLabel(repo) : `仓库 #${repoId}`
}

async function load() {
  loading.value = true
  try {
    ;[repos.value, skills.value] = await Promise.all([
      listRepositories(),
      listSkills(),
    ])
  } finally {
    loading.value = false
  }
}

function openRepositories() {
  form.location = ''
  repoDialogVisible.value = true
}

function openCreateSkill() {
  editingSkill.value = null
  skillForm.name = ''
  skillForm.description = ''
  skillForm.versionNote = ''
  skillForm.content = ''
  existingResources.value = []
  newResources.value = []
  removedResources.value = []
  createVisible.value = true
}

function normalizeName() {
  skillForm.name = skillForm.name.trim().toLowerCase()
}

function insertSkillTemplate() {
  if (skillForm.content.trim()) {
    ElMessage.warning('编辑器中已有内容，请先清空后再插入模板')
    return
  }
  const name = skillForm.name.trim() || 'my-skill'
  const description =
    skillForm.description.trim().replace(/\s+/g, ' ') || '描述这个技能适用的场景'
  skillForm.content = `---
name: ${name}
description: ${description}
---

# ${name}

## 使用场景

- 当用户需要……时使用此技能。

## 执行步骤

1. 确认输入信息是否完整。
2. 按步骤处理任务。
3. 输出清晰、可验证的结果。

## 注意事项

- 不要编造无法验证的信息。
- 涉及文件时说明文件路径和处理结果。
`
}

const TEXT_RESOURCE_EXTENSIONS = new Set([
  'txt', 'md', 'markdown', 'json', 'jsonl', 'yaml', 'yml', 'toml', 'ini', 'conf',
  'properties', 'xml', 'csv', 'tsv', 'html', 'htm', 'css', 'scss', 'less',
  'js', 'mjs', 'cjs', 'ts', 'tsx', 'jsx', 'vue', 'py', 'java', 'kt', 'kts',
  'c', 'h', 'cpp', 'hpp', 'cs', 'go', 'rs', 'rb', 'php', 'sql', 'sh', 'bash',
  'ps1', 'bat', 'cmd', 'gradle', 'dockerfile', 'gitignore', 'env.example',
])

function fileExtension(name: string) {
  const dot = name.lastIndexOf('.')
  return dot >= 0 ? name.slice(dot + 1).toLowerCase() : ''
}

function formatBytes(size: number) {
  if (size < 1024) return `${size} B`
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`
  return `${(size / 1024 / 1024).toFixed(1)} MB`
}

function isTextResource(file: File) {
  return (
    file.type.startsWith('text/') ||
    /(?:json|xml|javascript|yaml|x-sh)/i.test(file.type) ||
    TEXT_RESOURCE_EXTENSIONS.has(fileExtension(file.name))
  )
}

function arrayBufferToBase64(buffer: ArrayBuffer) {
  const bytes = new Uint8Array(buffer)
  let binary = ''
  const chunkSize = 0x8000
  for (let i = 0; i < bytes.length; i += chunkSize) {
    binary += String.fromCharCode(...bytes.subarray(i, i + chunkSize))
  }
  return btoa(binary)
}

function resourcePathOf(file: File, stripRoot: boolean) {
  const relative =
    (file as File & { webkitRelativePath?: string }).webkitRelativePath || file.name
  const parts = relative.replace(/\\/g, '/').split('/').filter(Boolean)
  if (stripRoot && parts.length > 1) parts.shift()
  return parts.join('/')
}

function parseSkillFrontmatter(content: string) {
  const name = content.match(/^name:\s*["']?([^"'\r\n]+)["']?\s*$/m)?.[1]?.trim() || ''
  const description =
    content.match(/^description:\s*["']?([^"'\r\n]+)["']?\s*$/m)?.[1]?.trim() || ''
  return { name, description }
}

async function onResourceFilesSelected(event: Event, stripRoot: boolean) {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files ?? [])
  if (!files.length) return

  const nextResources = new Map(newResources.value.map((resource) => [resource.path, resource]))
  let skillMdContent = ''
  for (const file of files) {
    const path = resourcePathOf(file, stripRoot)
    const segments = path.split('/')
    if (
      !path ||
      path.startsWith('/') ||
      segments.some(
        (segment) =>
          !segment ||
          segment === '.' ||
          segment === '..' ||
          segment.startsWith('.'),
      )
    ) {
      continue
    }
    if (path === 'SKILL.md') {
      skillMdContent = await file.text()
      continue
    }
    if (segments.some((segment) => segment.toLowerCase() === 'skill.md')) {
      continue
    }
    const binary = !isTextResource(file)
    const content = binary
      ? arrayBufferToBase64(await file.arrayBuffer())
      : await file.text()
    nextResources.set(path, {
      path,
      content,
      binary,
      sizeBytes: file.size,
    })
  }

  const replacedPaths = new Set(nextResources.keys())
  const retainedExisting = existingResources.value.filter(
    (resource) =>
      !removedResources.value.includes(resource.path) &&
      !replacedPaths.has(resource.path),
  )
  const allRows = [...retainedExisting, ...nextResources.values()]
  const totalBytes = allRows.reduce((sum, resource) => sum + resource.sizeBytes, 0)
  if (allRows.length > 200) {
    ElMessage.warning('附件数量不能超过 200 个')
    input.value = ''
    return
  }
  if (totalBytes > 15 * 1024 * 1024) {
    ElMessage.warning('附件总大小不能超过 15MB')
    input.value = ''
    return
  }

  newResources.value = [...nextResources.values()].sort((a, b) =>
    a.path.localeCompare(b.path),
  )
  if (skillMdContent && !skillForm.content.trim()) {
    skillForm.content = skillMdContent
    const metadata = parseSkillFrontmatter(skillMdContent)
    if (!skillForm.name && metadata.name) skillForm.name = metadata.name
    if (!skillForm.description && metadata.description) {
      skillForm.description = metadata.description
    }
  }
  input.value = ''
}

function removeSkillResource(resource: EditableSkillResource) {
  if (resource.existing) {
    if (!removedResources.value.includes(resource.path)) {
      removedResources.value.push(resource.path)
    }
    return
  }
  newResources.value = newResources.value.filter(
    (item) => item.path !== resource.path,
  )
}

async function doCreateSkill() {
  normalizeName()
  if (!/^[a-z0-9][a-z0-9-]{0,63}$/.test(skillForm.name)) {
    ElMessage.warning('技能名称仅支持小写字母、数字和短横线')
    return
  }
  if (!skillForm.description.trim()) {
    ElMessage.warning('请填写技能描述')
    return
  }
  if (!skillForm.content.trim()) {
    ElMessage.warning('请填写 SKILL.md 内容')
    return
  }
  if (skillForm.content.length > 256 * 1024) {
    ElMessage.warning('SKILL.md 内容不能超过 256KB')
    return
  }
  creating.value = true
  try {
    if (editingSkill.value) {
      await updateManualSkill(editingSkill.value.name, {
        description: skillForm.description.trim(),
        versionNote: skillForm.versionNote.trim(),
        content: skillForm.content,
        resources: newResources.value.map(({ path, content, binary }) => ({
          path,
          content,
          binary,
        })),
        removeResources: removedResources.value,
      })
      ElMessage.success('技能已更新')
    } else {
      await createManualSkill({
        name: skillForm.name,
        description: skillForm.description.trim(),
        versionNote: skillForm.versionNote.trim(),
        content: skillForm.content,
        resources: newResources.value.map(({ path, content, binary }) => ({
          path,
          content,
          binary,
        })),
      })
      ElMessage.success('技能已创建并启用')
    }
    createVisible.value = false
    editingSkill.value = null
    page.value = 1
    await load()
  } finally {
    creating.value = false
  }
}

async function openSkillView(skill: Skill) {
  viewVisible.value = true
  viewLoading.value = true
  viewSkill.value = null
  try {
    viewSkill.value = await getSkillDetail(skill.name)
  } catch {
    viewVisible.value = false
  } finally {
    viewLoading.value = false
  }
}

async function openSkillEdit(skill: Skill) {
  const detail = await getSkillDetail(skill.name)
  editingSkill.value = skill
  skillForm.name = detail.name
  skillForm.description = detail.description ?? ''
  skillForm.versionNote = detail.versionNote ?? ''
  skillForm.content = detail.content ?? ''
  existingResources.value = detail.resources ?? []
  newResources.value = []
  removedResources.value = []
  createVisible.value = true
}

async function removeSkill(skill: Skill) {
  try {
    await ElMessageBox.confirm(`删除技能「${skill.name}」？`, '删除技能', {
      type: 'warning',
    })
  } catch {
    return
  }
  deletingSkill.value = skill.name
  try {
    await deleteManualSkill(skill.name)
    ElMessage.success('技能已删除')
    await load()
  } finally {
    deletingSkill.value = ''
  }
}

async function toggleSkillDefault(skill: Skill, defaultAvailable: boolean) {
  togglingDefaultSkill.value = skill.name
  try {
    const updated = await setSkillDefault(skill.name, defaultAvailable)
    skill.defaultAvailable = updated.defaultAvailable
    ElMessage.success(
      defaultAvailable
        ? '已设为默认技能，普通对话将自动加载'
        : '已设为自定义智能体专用技能',
    )
  } catch {
    // 请求拦截器已提示
  } finally {
    togglingDefaultSkill.value = ''
  }
}

function onSkillDefaultChange(
  skill: Skill,
  value: string | number | boolean,
) {
  void toggleSkillDefault(skill, Boolean(value))
}

async function doAdd() {
  if (!form.location.trim()) {
    ElMessage.warning('请填写技能目录或仓库地址')
    return
  }
  adding.value = true
  try {
    await addRepository(form.type, form.location.trim())
    ElMessage.success('技能仓库已添加')
    form.location = ''
    await load()
  } finally {
    adding.value = false
  }
}

async function doDelete(repo: SkillRepository) {
  try {
    await ElMessageBox.confirm(`删除技能仓库「${repo.location}」？`, '删除仓库', {
      type: 'warning',
    })
  } catch {
    return
  }
  await deleteRepository(repo.id)
  if (repoFilter.value === repo.id) repoFilter.value = 0
  if (appliedRepoFilter.value === repo.id) appliedRepoFilter.value = 0
  await load()
}

async function onToggle(skill: Skill, enabled: boolean) {
  togglingSkill.value = skill.name
  try {
    await setSkillEnabled(skill.name, enabled)
    skill.enabled = enabled
    ElMessage.success(enabled ? '技能已启用' : '技能已禁用')
  } finally {
    togglingSkill.value = ''
  }
}

function onSkillEnabledChange(
  skill: Skill,
  value: string | number | boolean,
) {
  void onToggle(skill, Boolean(value))
}

function searchFilters() {
  appliedKeyword.value = keyword.value.trim()
  appliedRepoFilter.value = repoFilter.value
  page.value = 1
}

function resetFilters() {
  keyword.value = ''
  repoFilter.value = 0
  appliedKeyword.value = ''
  appliedRepoFilter.value = 0
  page.value = 1
}

watch(
  () => filteredSkills.value.length,
  () => {
    const maxPage = Math.max(1, Math.ceil(filteredSkills.value.length / pageSize.value))
    if (page.value > maxPage) page.value = maxPage
  },
)

onMounted(async () => {
  types.value = await listSkillTypes()
  await load()
})
</script>

<style scoped>
.skill-page {
  gap: 16px;
}

.skill-panel {
  min-height: 540px;
  padding: 18px 20px 14px;
}

.skill-toolbar {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: nowrap;
  padding-bottom: 15px;
  border-bottom: 1px solid var(--line-soft);
}

.filter-field {
  display: flex;
  flex: 0 0 auto;
  flex-direction: column;
  gap: 6px;
  color: var(--text-2);
  font-size: 11.5px;
  font-weight: 500;
}

.skill-toolbar-actions {
  display: flex;
  gap: 8px;
  flex: none;
  margin-left: auto;
}

.skill-list-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin: 18px 0 10px;
}

.skill-list-title {
  color: var(--text-1);
  font-size: 14px;
  font-weight: 600;
}

.skill-list-count {
  color: var(--text-3);
  font-size: 11.5px;
}

.skill-table {
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 10px;
}

.skill-row {
  display: grid;
  grid-template-columns: 180px minmax(200px, 1fr) 210px 66px 54px 170px;
  align-items: center;
  gap: 12px;
  min-height: 46px;
  padding: 0 14px;
  border-top: 1px solid var(--line-soft);
  color: var(--text-2);
  font-size: 12px;
}

.skill-row:first-child {
  border-top: 0;
}

.skill-row-head {
  min-height: 36px;
  background: var(--bg-page);
  color: var(--text-3);
  font-size: 11px;
  font-weight: 500;
}

.skill-row:not(.skill-row-head):hover {
  background: #fbfcfd;
}

.skill-name {
  overflow: hidden;
  color: var(--brand);
  font-family: var(--hg-mono);
  font-size: 12px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.skill-desc,
.skill-source {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.skill-desc {
  line-height: 1.5;
}

.skill-source {
  color: var(--text-3);
  font-family: var(--hg-mono);
  font-size: 11px;
}

.skill-enabled {
  display: flex;
  justify-content: flex-start;
}

.skill-default {
  display: flex;
  justify-content: flex-start;
}

.skill-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  white-space: nowrap;
}

.skill-actions :deep(.el-button.is-link) {
  min-width: 0;
  height: auto;
  padding: 0;
}

.skill-actions :deep(.el-button.is-link + .el-button.is-link) {
  margin-left: 0;
}

.repo-readonly {
  color: var(--text-3);
  font-size: 10.5px;
}

.skill-empty {
  display: flex;
  min-height: 220px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 9px;
  border: 1px dashed var(--line);
  border-radius: 10px;
  color: var(--text-3);
  font-size: 12.5px;
}

.skill-empty .el-icon {
  font-size: 28px;
}

.repo-dialog {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.repo-form {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 14px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--bg-page);
}

.repo-form-grid {
  display: grid;
  grid-template-columns: 150px minmax(0, 1fr);
  gap: 12px;
}

.repo-list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: var(--text-2);
  font-size: 12px;
  font-weight: 500;
}

.repo-list {
  display: flex;
  max-height: 280px;
  flex-direction: column;
  gap: 7px;
  overflow-y: auto;
}

.repo-row {
  display: grid;
  grid-template-columns: 92px minmax(0, 1fr) auto auto;
  align-items: center;
  gap: 9px;
  padding: 9px 10px;
  border: 1px solid var(--line-soft);
  border-radius: 8px;
  background: #fff;
}

.repo-type {
  color: var(--brand);
  font-size: 11.5px;
  font-weight: 500;
}

.repo-location {
  overflow: hidden;
  color: var(--text-2);
  font-family: var(--hg-mono);
  font-size: 10.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.repo-error {
  padding: 2px 6px;
  border-radius: 100px;
  background: #fff1f1;
  color: #c43737;
  font-size: 10px;
}

.repo-empty {
  padding: 26px;
  border: 1px dashed var(--line);
  border-radius: 9px;
  color: var(--text-3);
  font-size: 12.5px;
  text-align: center;
}

.skill-create-form {
  display: flex;
  flex-direction: column;
  gap: 15px;
}

.skill-create-form .filter-field {
  width: 100%;
}

.field-hint {
  color: var(--text-3);
  font-size: 10.5px;
  font-weight: 400;
  line-height: 1.45;
}

.skill-md-field {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.skill-md-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  color: var(--text-2);
  font-size: 11.5px;
  font-weight: 500;
}

.skill-md-sub {
  margin-left: 8px;
  color: var(--text-3);
  font-size: 10.5px;
  font-weight: 400;
}

.skill-md-editor :deep(.el-textarea__inner) {
  min-height: 320px !important;
  padding: 12px 13px;
  color: #27302e;
  font-family: var(--hg-mono);
  font-size: 11.5px;
  line-height: 1.65;
  tab-size: 2;
}

.skill-md-tip {
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--brand-tint);
  color: var(--text-2);
  font-size: 10.5px;
  line-height: 1.5;
}

.skill-resource-field {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.skill-resource-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.skill-resource-input {
  display: none;
}

.skill-resource-list {
  display: flex;
  max-height: 210px;
  flex-direction: column;
  gap: 6px;
  overflow-y: auto;
  padding: 8px;
  border: 1px solid var(--line);
  border-radius: 9px;
  background: #fff;
}

.skill-resource-row {
  display: grid;
  grid-template-columns: 38px minmax(0, 1fr) 76px 22px;
  align-items: center;
  gap: 8px;
  min-height: 30px;
  padding: 4px 7px;
  border-radius: 7px;
  background: #fafbfa;
  color: var(--text-2);
  font-size: 10.5px;
}

.skill-resource-type {
  display: inline-grid;
  min-width: 34px;
  height: 19px;
  place-items: center;
  border-radius: 5px;
  background: var(--brand-tint);
  color: var(--brand);
  font-family: var(--hg-mono);
  font-size: 9px;
  font-weight: 600;
}

.skill-resource-path {
  overflow: hidden;
  font-family: var(--hg-mono);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.skill-resource-size {
  color: var(--text-3);
  text-align: right;
  white-space: nowrap;
}

.skill-resource-remove {
  width: 22px;
  height: 22px;
  padding: 0;
  border: 0;
  border-radius: 5px;
  background: transparent;
  color: var(--text-3);
  font-size: 16px;
  line-height: 20px;
  cursor: pointer;
}

.skill-resource-remove:hover {
  background: #fff0f0;
  color: #c43737;
}

.skill-resource-empty {
  padding: 12px;
  border: 1px dashed var(--line);
  border-radius: 9px;
  color: var(--text-3);
  font-size: 10.5px;
  text-align: center;
}

:global(.skill-create-dialog) {
  max-width: calc(100vw - 32px);
}

:global(.skill-create-dialog .el-dialog__body) {
  max-height: 74vh;
  overflow-y: auto;
}

.skill-view-loading {
  display: flex;
  min-height: 140px;
  align-items: center;
  justify-content: center;
  gap: 9px;
  color: var(--brand);
  font-size: 11.5px;
}

.skill-view-pulse {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--brand);
  animation: skill-view-pulse 1.4s ease-out infinite;
}

.skill-view {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.skill-view-summary {
  display: grid;
  grid-template-columns: 1.2fr 1.4fr 1fr 0.8fr;
  gap: 1px;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--line-soft);
}

.skill-view-item {
  display: flex;
  min-width: 0;
  min-height: 56px;
  flex-direction: column;
  justify-content: center;
  gap: 5px;
  padding: 9px 11px;
  background: #fff;
}

.skill-view-item span {
  color: var(--text-3);
  font-size: 10.5px;
}

.skill-view-item strong {
  overflow: hidden;
  color: var(--text-1);
  font-size: 11.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.skill-view-item strong.is-on {
  color: var(--brand);
}

.skill-view-desc,
.skill-view-note {
  padding: 9px 11px;
  border: 1px solid var(--line-soft);
  border-radius: 8px;
  color: var(--text-2);
  font-size: 11.5px;
  line-height: 1.55;
}

.skill-view-note {
  background: var(--bg-page);
  color: var(--text-3);
}

.skill-view-resource-block {
  display: flex;
  flex-direction: column;
  gap: 7px;
  padding: 10px 11px;
  border: 1px solid var(--line-soft);
  border-radius: 9px;
}

.skill-view-resource-title {
  color: var(--text-1);
  font-size: 11.5px;
  font-weight: 600;
}

.skill-view-resource-title span {
  display: inline-flex;
  min-width: 20px;
  height: 18px;
  align-items: center;
  justify-content: center;
  margin-left: 5px;
  padding: 0 6px;
  border-radius: 999px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 10px;
}

.skill-view-resource-list {
  display: flex;
  max-height: 160px;
  flex-direction: column;
  gap: 5px;
  overflow-y: auto;
}

.skill-view-resource-row {
  display: grid;
  grid-template-columns: 38px minmax(0, 1fr) 76px;
  align-items: center;
  gap: 8px;
  color: var(--text-2);
  font-family: var(--hg-mono);
  font-size: 10px;
}

.skill-view-resource-row > span:nth-child(2) {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.skill-view-resource-row > span:last-child {
  color: var(--text-3);
  text-align: right;
}

.skill-view-content {
  max-height: 410px;
  overflow: auto;
  margin: 0;
  padding: 13px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: #fbfcfb;
  color: #27302e;
  font-family: var(--hg-mono);
  font-size: 11px;
  line-height: 1.65;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

:global(.skill-view-dialog) {
  max-width: calc(100vw - 32px);
}

:global(.skill-view-dialog .el-dialog__body) {
  max-height: 74vh;
  overflow-y: auto;
}

@keyframes skill-view-pulse {
  0% {
    box-shadow: 0 0 0 0 rgba(15, 118, 110, 0.32);
  }
  70% {
    box-shadow: 0 0 0 7px rgba(15, 118, 110, 0);
  }
  100% {
    box-shadow: 0 0 0 0 rgba(15, 118, 110, 0);
  }
}

@media (max-width: 900px) {
  .skill-toolbar {
    align-items: stretch;
    flex-wrap: wrap;
  }
  .skill-toolbar-actions {
    margin-left: 0;
  }
  .skill-table {
    overflow-x: auto;
  }
  .skill-row {
    min-width: 930px;
  }
  .repo-form-grid {
    grid-template-columns: 1fr;
  }
  .skill-view-summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
