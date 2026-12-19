<template>
  <div class="hg-view">
    <header class="page-head">
      <div>
        <h1>自定义智能体</h1>
        <p>基于 AgentScope：把技能、MCP 与子智能体组合成自己的助手</p>
      </div>
      <div class="head-actions">
        <div class="agent-view-toggle" role="group" aria-label="智能体显示方式">
          <button
            type="button"
            class="agent-view-btn"
            :class="{ active: viewMode === 'list' }"
            title="列表显示"
            aria-label="列表显示"
            @click="setViewMode('list')"
          >
            <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
              <path d="M4 5.25h12M4 10h12M4 14.75h12" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" />
              <circle cx="1.8" cy="5.25" r="0.9" fill="currentColor" />
              <circle cx="1.8" cy="10" r="0.9" fill="currentColor" />
              <circle cx="1.8" cy="14.75" r="0.9" fill="currentColor" />
            </svg>
          </button>
          <button
            type="button"
            class="agent-view-btn"
            :class="{ active: viewMode === 'grid' }"
            title="卡片显示"
            aria-label="卡片显示"
            @click="setViewMode('grid')"
          >
            <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
              <rect x="3" y="3" width="5.5" height="5.5" rx="1.1" stroke="currentColor" stroke-width="1.6" />
              <rect x="11.5" y="3" width="5.5" height="5.5" rx="1.1" stroke="currentColor" stroke-width="1.6" />
              <rect x="3" y="11.5" width="5.5" height="5.5" rx="1.1" stroke="currentColor" stroke-width="1.6" />
              <rect x="11.5" y="11.5" width="5.5" height="5.5" rx="1.1" stroke="currentColor" stroke-width="1.6" />
            </svg>
          </button>
        </div>
        <span style="font-size: 12px; color: var(--text-3)">共 {{ agents.length }} 个智能体</span>
        <el-button
          v-if="auth.hasPermi('agent:custom:add')"
          type="primary"
          @click="openCreate"
        >
          新建智能体
        </el-button>
      </div>
    </header>

    <section v-if="viewMode === 'grid'" class="agents">
      <article v-for="a in agents" :key="a.id" class="agent">
        <div class="agent-h">
          <h3 :title="a.name">{{ a.name }}</h3>
          <span class="spacer"></span>
          <span class="chip" :class="a.subagent ? 'chip-on' : ''">
            {{ a.subagent ? '子智能体' : '主智能体' }}
          </span>
          <span class="chip">统一模型</span>
        </div>
        <p class="agent-d">{{ a.sysPrompt }}</p>
        <div class="agent-tags">
          <template v-if="splitCsv(a.skillNames).length">
            <span v-for="s in splitCsv(a.skillNames)" :key="s" class="tag">#{{ s }}</span>
          </template>
          <span v-else class="tag tag-empty">未绑定技能</span>
          <span v-for="m in splitCsv(a.mcpNames)" :key="m" class="tag tag-mcp">@{{ m }}</span>
          <span class="chip" :class="subCount(a.subagents) > 0 ? 'chip-on' : ''">
            子智能体 ×{{ subCount(a.subagents) }}
          </span>
        </div>
        <div class="agent-f">
          <el-button
            v-if="auth.hasPermi('agent:custom:query')"
            size="small"
            @click="openStructure(a)"
          >
            查看
          </el-button>
          <el-button
            v-if="auth.hasPermi('agent:custom:edit')"
            size="small"
            @click="openEdit(a)"
          >
            编辑
          </el-button>
          <el-button
            v-if="auth.hasPermi('agent:custom:test')"
            size="small"
            @click="openTest(a)"
          >
            测试
          </el-button>
          <span class="spacer"></span>
          <el-button
            v-if="auth.hasPermi('agent:custom:remove')"
            link
            type="danger"
            @click="doDelete(a)"
          >
            删除
          </el-button>
        </div>
      </article>

      <button
        v-if="auth.hasPermi('agent:custom:add')"
        class="agent-add"
        @click="openCreate"
      >
        <span class="plus">
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M12 5v14M5 12h14" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" /></svg>
        </span>
        <b>新建智能体</b>
        <span class="sm">用技能、MCP、子智能体自由组合</span>
      </button>
    </section>

    <section v-else class="agent-list">
      <div class="agent-list-head">
        <span>智能体</span>
        <span>能力</span>
        <span>子智能体</span>
        <span>模型 / 类型</span>
        <span>操作</span>
      </div>
      <div v-for="a in agents" :key="a.id" class="agent-list-row">
        <div class="agent-list-main">
          <h3 :title="a.name">{{ a.name }}</h3>
          <p :title="a.sysPrompt">{{ a.sysPrompt }}</p>
        </div>
        <div class="agent-list-tags">
          <template v-if="splitCsv(a.skillNames).length">
            <span v-for="s in splitCsv(a.skillNames)" :key="s" class="tag">#{{ s }}</span>
          </template>
          <span v-else class="tag tag-empty">未绑定技能</span>
          <span v-for="m in splitCsv(a.mcpNames)" :key="m" class="tag tag-mcp">@{{ m }}</span>
        </div>
        <span class="agent-list-count">
          <span :class="{ 'is-on': subCount(a.subagents) > 0 }">×{{ subCount(a.subagents) }}</span>
        </span>
        <div class="agent-list-model">
          <span class="chip">统一模型</span>
          <span class="agent-role-text" :class="{ 'is-sub': a.subagent }">
            {{ a.subagent ? '子智能体' : '主智能体' }}
          </span>
        </div>
        <div class="agent-list-actions">
          <el-button
            v-if="auth.hasPermi('agent:custom:query')"
            link
            type="primary"
            @click="openStructure(a)"
          >
            查看
          </el-button>
          <el-button
            v-if="auth.hasPermi('agent:custom:edit')"
            link
            type="primary"
            @click="openEdit(a)"
          >
            编辑
          </el-button>
          <el-button
            v-if="auth.hasPermi('agent:custom:test')"
            link
            type="primary"
            @click="openTest(a)"
          >
            测试
          </el-button>
          <el-button
            v-if="auth.hasPermi('agent:custom:remove')"
            link
            type="danger"
            @click="doDelete(a)"
          >
            删除
          </el-button>
        </div>
      </div>
      <button
        v-if="auth.hasPermi('agent:custom:add')"
        class="agent-list-add"
        type="button"
        @click="openCreate"
      >
        <span>＋</span>
        新建智能体
      </button>
    </section>

    <el-dialog
      v-model="dialogVisible"
      :title="editing ? '编辑智能体' : '新建智能体'"
      width="min(920px, 94vw)"
      top="4vh"
      class="agent-dialog"
    >
      <el-form label-width="90px">
        <el-form-item label="名称">
          <el-input v-model="form.name" placeholder="智能体名称" />
        </el-form-item>
        <el-form-item label="系统提示">
          <el-input v-model="form.sysPrompt" type="textarea" :rows="3" placeholder="描述它的角色与职责" />
        </el-form-item>
        <el-form-item label="输出格式">
          <el-select v-model="form.outputMode" style="width: 100%">
            <el-option label="普通 Markdown" value="MARKDOWN" />
            <el-option label="自动卡片" value="CARD" />
            <el-option label="自定义 HTML 模板" value="HTML" />
          </el-select>
          <div v-if="form.outputMode === 'MARKDOWN'" class="sub-hint">
            保留模型原始 Markdown 回答，不附加卡片格式要求。
          </div>
          <div v-else-if="form.outputMode === 'CARD'" class="sub-hint">
            自动要求模型输出内嵌 HTML 信息卡片，卡片结构和样式由系统提供。
          </div>
          <div v-else class="sub-hint">
            自定义模板可填写包含
            <span v-pre><code>{{title}}</code>、<code>{{summary}}</code>、<code>{{content}}</code></span>
            等占位符的 HTML。
          </div>
        </el-form-item>
        <el-form-item v-if="form.outputMode === 'HTML'" label="卡片模板">
          <el-input
            v-model="form.outputTemplate"
            type="textarea"
            :rows="9"
            placeholder="填写 HTML 片段，例如：<section class=&quot;my-card&quot;><h2>{{title}}</h2><p>{{summary}}</p><div>{{content}}</div></section>"
          />
        </el-form-item>
        <el-form-item label="子智能体">
          <div class="agent-role-picker">
            <el-radio-group v-model="form.subagent">
              <el-radio-button :value="false">否</el-radio-button>
              <el-radio-button :value="true">是</el-radio-button>
            </el-radio-group>
            <span class="sub-hint inline">
              选择“是”后，该智能体不会出现在对话的智能体选择列表中。
            </span>
          </div>
        </el-form-item>
        <el-form-item label="技能">
          <el-select v-model="form.skillNames" multiple style="width: 100%" placeholder="选择启用的技能">
            <el-option
              v-for="s in enabledSkills"
              :key="s.name"
              :label="s.name"
              :value="s.name"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="MCP">
          <el-select v-model="form.mcpNames" multiple style="width: 100%" placeholder="选择启用的 MCP 服务">
            <el-option
              v-for="m in enabledMcpServers"
              :key="m.id"
              :label="m.name"
              :value="m.name"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="子智能体">
          <div class="sub-list">
            <div v-for="(s, i) in form.subagents" :key="i" class="sub-card">
              <div class="sub-head">
                <div class="sub-title">
                  <span class="sub-index">{{ i + 1 }}</span>
                  <span class="sub-title-text">
                    {{
                      s.mode === 'existing'
                        ? selectedAgent(s)?.name || '选择已有智能体'
                        : s.name || '新建子智能体'
                    }}
                  </span>
                </div>
                <el-radio-group v-model="s.mode" size="small" @change="onSubModeChange(s)">
                  <el-radio-button value="existing">选择已有</el-radio-button>
                  <el-radio-button value="custom">新建</el-radio-button>
                </el-radio-group>
                <el-button link type="danger" @click="removeSub(i)">移除</el-button>
              </div>

              <template v-if="s.mode === 'existing'">
                <el-select
                  v-model="s.agentId"
                  filterable
                  style="width: 100%"
                  placeholder="选择一个已保存的智能体"
                  @change="onPickAgent(s)"
                >
                  <el-option
                    v-for="a in selectableAgents"
                    :key="a.id"
                    :label="a.name"
                    :value="a.id"
                  >
                    <div class="agent-option">
                      <span>{{ a.name }}</span>
                    </div>
                  </el-option>
                </el-select>
                <div v-if="selectedAgent(s)" class="sub-preview">
                  <span class="preview-label">能力</span>
                  <span
                    v-for="skill in splitCsv(selectedAgent(s)?.skillNames)"
                    :key="skill"
                    class="preview-tag"
                  >
                    #{{ skill }}
                  </span>
                  <span
                    v-for="mcp in splitCsv(selectedAgent(s)?.mcpNames)"
                    :key="mcp"
                    class="preview-tag preview-tag-mcp"
                  >
                    @{{ mcp }}
                  </span>
                  <span
                    v-if="
                      !splitCsv(selectedAgent(s)?.skillNames).length &&
                      !splitCsv(selectedAgent(s)?.mcpNames).length
                    "
                    class="sub-hint inline"
                  >
                    使用该智能体自身的默认能力
                  </span>
                </div>
                <div class="sub-hint">调用时读取该智能体当前的系统提示、技能和 MCP 配置。</div>
              </template>

              <template v-else>
                <div class="sub-grid two">
                  <el-input v-model="s.name" placeholder="子智能体名称" />
                  <el-input v-model="s.description" placeholder="描述：主智能体何时调用它" />
                </div>
                <el-input
                  v-model="s.sysPrompt"
                  class="sub-prompt"
                  type="textarea"
                  :rows="2"
                  placeholder="系统提示（可选，留空则使用描述）"
                />
                <div class="sub-grid two">
                  <el-select
                    v-model="s.skillNames"
                    multiple
                    collapse-tags
                    collapse-tags-tooltip
                    placeholder="选择技能"
                  >
                    <el-option
                      v-for="sk in enabledSkills"
                      :key="sk.name"
                      :label="sk.name"
                      :value="sk.name"
                    />
                  </el-select>
                  <el-select
                    v-model="s.mcpNames"
                    multiple
                    collapse-tags
                    collapse-tags-tooltip
                    placeholder="选择 MCP 服务"
                  >
                    <el-option
                      v-for="m in enabledMcpServers"
                      :key="m.id"
                      :label="m.name"
                      :value="m.name"
                    />
                  </el-select>
                </div>
                <div class="sub-hint">内联子智能体会随父智能体一起保存，不需要先创建独立智能体。</div>
              </template>
            </div>
            <button type="button" class="sub-add" @click="addSub">
              <span>+</span>
              添加子智能体
            </button>
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button
          v-if="
            editing
              ? auth.hasPermi('agent:custom:edit')
              : auth.hasPermi('agent:custom:add')
          "
          type="primary"
          :loading="saving"
          @click="save"
        >
          保存
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="testVisible" title="测试智能体" width="520px">
      <el-input v-model="testMessage" type="textarea" :rows="3" placeholder="发一句话试试" />
      <div v-if="testing" class="test-loading">
        正在执行智能体测试。包含子智能体时可能需要数分钟，请勿关闭弹窗。
      </div>
      <div v-if="testReply" class="test-reply">{{ testReply }}</div>
      <template #footer>
        <el-button @click="testVisible = false">关闭</el-button>
        <el-button
          v-if="auth.hasPermi('agent:custom:test')"
          type="primary"
          :loading="testing"
          @click="runTest"
        >
          发送
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="structureVisible"
      :title="structureRoot ? `智能体结构 · ${structureRoot.name}` : '智能体结构'"
      width="min(1400px, 96vw)"
      class="agent-structure-dialog"
    >
      <div class="agent-mind-map-canvas">
        <ul v-if="structureTree" class="agent-mind-map">
          <AgentMindMapNode :node="structureTree" root />
        </ul>
      </div>
      <template #footer>
        <el-button type="primary" @click="structureVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createCustomAgent,
  deleteCustomAgent,
  listCustomAgents,
  testCustomAgent,
  updateCustomAgent,
  type CustomAgent,
  type SubagentSpec,
} from '@/api/customAgent'
import { listSkills, type Skill } from '@/api/skill'
import { listMcpServers, type McpServer } from '@/api/mcp'
import { useAuthStore } from '@/stores/auth'
import AgentMindMapNode from '@/components/AgentMindMapNode.vue'
import type { AgentMindMapNode as AgentMindMapNodeData } from '@/types/agentStructure'

const auth = useAuthStore()
const agents = ref<CustomAgent[]>([])
const skills = ref<Skill[]>([])
const mcpServers = ref<McpServer[]>([])
const storedViewMode = localStorage.getItem('custom-agent-view-mode')
const viewMode = ref<'grid' | 'list'>(storedViewMode === 'list' ? 'list' : 'grid')
const enabledSkills = computed(() => skills.value.filter((skill) => skill.enabled))
const enabledMcpServers = computed(() => mcpServers.value.filter((server) => server.enabled))

const dialogVisible = ref(false)
const editing = ref<CustomAgent | null>(null)
const saving = ref(false)
const testVisible = ref(false)
const testing = ref(false)
const testAgent = ref<CustomAgent | null>(null)
const testMessage = ref('')
const testReply = ref('')
const structureVisible = ref(false)
const structureRoot = ref<CustomAgent | null>(null)
const structureTree = ref<AgentMindMapNodeData | null>(null)

const form = reactive({
  name: '',
  sysPrompt: '',
  outputMode: 'MARKDOWN' as 'MARKDOWN' | 'CARD' | 'HTML',
  outputTemplate: '',
  subagent: false,
  skillNames: [] as string[],
  mcpNames: [] as string[],
  subagents: [] as SubagentSpec[],
})

const selectableAgents = computed(() =>
  agents.value.filter((a) => a.id !== editing.value?.id),
)

function setViewMode(mode: 'grid' | 'list') {
  viewMode.value = mode
}

watch(viewMode, (mode) => {
  localStorage.setItem('custom-agent-view-mode', mode)
})

async function load() {
  agents.value = await listCustomAgents()
}

function resetForm() {
  form.name = ''
  form.sysPrompt = ''
  form.outputMode = 'MARKDOWN'
  form.outputTemplate = ''
  form.subagent = false
  form.skillNames = []
  form.mcpNames = []
  form.subagents = []
}

function openCreate() {
  editing.value = null
  resetForm()
  dialogVisible.value = true
}

function openEdit(a: CustomAgent) {
  editing.value = a
  form.name = a.name
  form.sysPrompt = a.sysPrompt
  form.outputMode = a.outputMode ?? 'MARKDOWN'
  form.outputTemplate = a.outputTemplate ?? ''
  form.subagent = Boolean(a.subagent)
  form.skillNames = splitCsv(a.skillNames)
  form.mcpNames = splitCsv(a.mcpNames)
  form.subagents = parseSubs(a.subagents).map(normalizeSub)
  dialogVisible.value = true
}

function addSub() {
  const useExisting = selectableAgents.value.length > 0
  form.subagents.push({
    mode: useExisting ? 'existing' : 'custom',
    agentId: undefined,
    name: '',
    description: '',
    sysPrompt: '',
    skillNames: useExisting ? [] : [...form.skillNames],
    mcpNames: useExisting ? [] : [...form.mcpNames],
  })
}

function removeSub(index: number) {
  form.subagents.splice(index, 1)
}

function selectedAgent(spec: SubagentSpec): CustomAgent | undefined {
  return agents.value.find((agent) => agent.id === spec.agentId)
}

function onPickAgent(spec: SubagentSpec) {
  const agent = selectedAgent(spec)
  if (!agent) return
  spec.name = agent.name
  spec.description = agent.sysPrompt?.slice(0, 120) || `调用智能体 ${agent.name}`
}

function onSubModeChange(spec: SubagentSpec) {
  if (spec.mode !== 'custom') return
  if (!spec.skillNames?.length) spec.skillNames = [...form.skillNames]
  if (!spec.mcpNames?.length) spec.mcpNames = [...form.mcpNames]
}

async function save() {
  if (!form.name.trim() || !form.sysPrompt.trim()) {
    ElMessage.warning('请填写名称和系统提示')
    return
  }
  if (form.outputMode === 'HTML' && !form.outputTemplate.trim()) {
    ElMessage.warning('请填写自定义 HTML 卡片模板')
    return
  }
  saving.value = true
  try {
    const payload = {
      ...form,
      subagents: form.subagents
        .filter((s) =>
          s.mode === 'existing' ? Boolean(s.agentId) : Boolean(s.name.trim()),
        )
        .map((s): SubagentSpec =>
          s.mode === 'existing'
            ? {
                mode: 'existing',
                agentId: s.agentId,
                name: s.name.trim(),
                description: s.description?.trim() ?? '',
              }
            : {
                mode: 'custom',
                name: s.name.trim(),
                description: s.description?.trim() ?? '',
                sysPrompt: s.sysPrompt?.trim() ?? '',
                skillNames: s.skillNames ?? [],
                mcpNames: s.mcpNames ?? [],
              },
        ),
    }
    if (editing.value) {
      await updateCustomAgent(editing.value.id, payload)
    } else {
      await createCustomAgent(payload)
    }
    ElMessage.success('已保存')
    dialogVisible.value = false
    await load()
  } catch {
    // 拦截器已提示
  } finally {
    saving.value = false
  }
}

async function doDelete(a: CustomAgent) {
  await ElMessageBox.confirm(`删除智能体「${a.name}」？`, '提示', { type: 'warning' })
  await deleteCustomAgent(a.id)
  await load()
}

function openTest(a: CustomAgent) {
  testAgent.value = a
  testMessage.value = ''
  testReply.value = ''
  testVisible.value = true
}

function openStructure(a: CustomAgent) {
  structureRoot.value = a
  structureTree.value = buildMindMap(a)
  structureVisible.value = true
}

function buildMindMap(root: CustomAgent): AgentMindMapNodeData {
  const problemNode = (
    key: string,
    name: string,
    problem: string,
  ): AgentMindMapNodeData => ({
    key,
    name,
    role: 'existing',
    roleLabel: '子智能体',
    description: '',
    skills: [],
    tools: [],
    problem,
    children: [],
  })

  const walkAgent = (
    agent: CustomAgent,
    depth: number,
    ancestors: Set<number>,
    role: AgentMindMapNodeData['role'],
    roleLabel: string,
    keyPrefix: string,
  ): AgentMindMapNodeData => {
    const node: AgentMindMapNodeData = {
      key: keyPrefix,
      name: agent.name,
      role,
      roleLabel,
      description: agent.sysPrompt,
      skills: splitCsv(agent.skillNames),
      tools: splitCsv(agent.mcpNames),
      children: [],
    }

    const specs = parseSubs(agent.subagents).map(normalizeSub)
    specs.forEach((spec, index) => {
      const key = `${keyPrefix}-${index}`
      if (spec.mode === 'existing' || spec.agentId) {
        const child = agents.value.find((item) => item.id === spec.agentId)
        if (!child) {
          node.children.push(
            problemNode(
              key,
              spec.name || `智能体 #${spec.agentId ?? '?'}`,
              '引用已失效',
            ),
          )
          return
        }
        if (ancestors.has(child.id)) {
          node.children.push(problemNode(key, child.name, '检测到循环引用'))
          return
        }
        if (depth >= 5) {
          node.children.push(problemNode(key, child.name, '层级过深，已折叠'))
          return
        }
        const nextAncestors = new Set(ancestors)
        nextAncestors.add(child.id)
        node.children.push(
          walkAgent(
            child,
            depth + 1,
            nextAncestors,
            'existing',
            '子智能体',
            key,
          ),
        )
        return
      }

      node.children.push({
        key,
        name: spec.name || '内联子智能体',
        role: 'inline',
        roleLabel: '内联子智能体',
        description: spec.description || spec.sysPrompt || '',
        skills: spec.skillNames ?? [],
        tools: spec.mcpNames ?? [],
        children: [],
      })
    })
    return node
  }

  return walkAgent(
    root,
    0,
    new Set([root.id]),
    'main',
    root.subagent ? '子智能体' : '主智能体',
    `root-${root.id}`,
  )
}

async function runTest() {
  if (!testAgent.value || !testMessage.value.trim()) return
  testing.value = true
  try {
    const res = await testCustomAgent(testAgent.value.id, testMessage.value.trim())
    testReply.value = res.reply
  } catch {
    // 拦截器已提示
  } finally {
    testing.value = false
  }
}

function splitCsv(value?: string): string[] {
  if (!value) return []
  return value
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean)
}

/** 兼容旧版子智能体 JSON，并补齐新建子智能体需要的字段。 */
function normalizeSub(raw: SubagentSpec): SubagentSpec {
  return {
    ...raw,
    mode: raw.mode ?? (raw.agentId ? 'existing' : 'custom'),
    agentId: raw.agentId != null ? Number(raw.agentId) : undefined,
    name: raw.name ?? '',
    description: raw.description ?? '',
    sysPrompt: raw.sysPrompt ?? '',
    skillNames: normalizeList(raw.skillNames),
    mcpNames: normalizeList(raw.mcpNames),
  }
}

function normalizeList(value?: string[] | string): string[] {
  if (Array.isArray(value)) return value
  return splitCsv(value)
}

function parseSubs(value?: string): SubagentSpec[] {
  if (!value) return []
  try {
    return JSON.parse(value)
  } catch {
    return []
  }
}

function subCount(value?: string): number {
  return parseSubs(value).length
}

onMounted(async () => {
  ;[agents.value, skills.value, mcpServers.value] = await Promise.all([
    listCustomAgents(),
    listSkills(),
    listMcpServers(),
  ])
})
</script>

<style scoped>
.agent-view-toggle {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 3px;
  border-radius: 11px;
  background: #f1f2f3;
}

.agent-role-picker {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.agent-list-model {
  display: flex;
  min-width: 0;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
}

.agent-role-text {
  color: var(--text-3);
  font-size: 10px;
}

.agent-role-text.is-sub {
  color: var(--brand);
}

.agent-view-btn {
  display: inline-grid;
  width: 32px;
  height: 30px;
  padding: 0;
  place-items: center;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: #6f7477;
  cursor: pointer;
  transition:
    background-color 150ms ease,
    box-shadow 150ms ease,
    color 150ms ease;
}

.agent-view-btn svg {
  width: 18px;
  height: 18px;
}

.agent-view-btn:hover {
  color: #363b3d;
}

.agent-view-btn.active {
  background: #fff;
  color: #25292b;
  box-shadow:
    0 1px 2px rgba(23, 30, 27, 0.08),
    0 3px 8px rgba(23, 30, 27, 0.08);
}

.agent-list {
  display: flex;
  width: 100%;
  max-width: none;
  flex-direction: column;
  overflow-x: auto;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--bg-card);
}

.agent-list-head,
.agent-list-row {
  display: grid;
  grid-template-columns: minmax(250px, 1.4fr) minmax(190px, 0.9fr) 82px 90px 148px;
  align-items: center;
  gap: 14px;
  min-width: 930px;
  padding: 0 18px;
}

.agent-list-head {
  min-height: 36px;
  background: var(--bg-page);
  color: var(--text-3);
  font-size: 11px;
  font-weight: 500;
}

.agent-list-row {
  min-height: 70px;
  border-top: 1px solid var(--line-soft);
}

.agent-list-row:hover {
  background: #fbfcfd;
}

.agent-list-main {
  min-width: 0;
}

.agent-list-main h3 {
  overflow: hidden;
  margin: 0;
  color: var(--text-1);
  font-size: 13.5px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.agent-list-main p {
  display: -webkit-box;
  overflow: hidden;
  margin: 5px 0 0;
  color: var(--text-2);
  font-size: 11.5px;
  line-height: 1.45;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.agent-list-tags {
  display: flex;
  max-height: 48px;
  flex-wrap: wrap;
  align-content: center;
  gap: 5px;
  overflow: hidden;
}

.agent-list-count {
  color: var(--text-3);
  font-size: 11.5px;
}

.agent-list-count span.is-on {
  color: var(--brand);
  font-weight: 600;
}

.agent-list-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  white-space: nowrap;
}

.agent-list-actions :deep(.el-button.is-link) {
  min-width: 0;
  height: auto;
  padding: 0;
}

.agent-list-actions :deep(.el-button.is-link + .el-button.is-link) {
  margin-left: 0;
}

.agent-list-add {
  min-width: 930px;
  height: 48px;
  border: 0;
  border-top: 1px dashed var(--line);
  background: transparent;
  color: var(--brand);
  font-family: inherit;
  font-size: 12.5px;
  cursor: pointer;
}

.agent-list-add:hover {
  background: var(--brand-tint);
}

.agent-list-add span {
  margin-right: 5px;
  font-size: 15px;
}

.agent-mind-map-canvas {
  min-height: 420px;
  overflow: auto;
  padding: 12px 20px 28px;
  border: 1px solid var(--line-soft);
  border-radius: 12px;
  background:
    radial-gradient(circle at 50% 0%, rgba(15, 118, 110, 0.045), transparent 280px),
    #fbfcfb;
}

.agent-mind-map {
  display: flex;
  min-width: max-content;
  justify-content: center;
  margin: 0;
  padding: 8px 24px 0;
  list-style: none;
}

:global(.agent-structure-dialog) {
  display: flex;
  max-height: 90vh;
  flex-direction: column;
}

:global(.agent-structure-dialog .el-dialog__body) {
  max-height: calc(90vh - 150px);
  overflow-y: auto;
}

.model-row {
  display: flex;
  gap: 8px;
  width: 100%;
}
.sub-list {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.sub-card {
  padding: 14px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--bg-page);
}

.sub-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 10px;
}

.sub-title {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 8px;
}

.sub-index {
  width: 20px;
  height: 20px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 50%;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 11px;
  font-weight: 600;
}

.sub-title-text {
  overflow: hidden;
  color: var(--text-1);
  font-size: 13px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.sub-grid {
  display: grid;
  gap: 8px;
  margin-top: 8px;
}

.sub-grid.two {
  grid-template-columns: 1fr 1fr;
}

.sub-model-grid {
  grid-template-columns: 140px minmax(0, 1fr) 170px;
}

.sub-prompt {
  margin-top: 8px;
}

.sub-preview {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-top: 10px;
}

.preview-label {
  color: var(--text-3);
  font-size: 11px;
}

.preview-tag {
  padding: 3px 8px;
  border-radius: 999px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 10px;
}

.preview-tag-mcp {
  background: #eef6f2;
  color: #2f6f57;
}

.sub-hint {
  margin-top: 8px;
  color: var(--text-3);
  font-size: 11px;
  line-height: 1.55;
}

.sub-hint.inline {
  margin-top: 0;
}

.agent-option {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.agent-option-meta {
  color: var(--text-3);
  font-size: 11px;
}

.sub-add {
  width: 100%;
  height: 40px;
  border: 1px dashed var(--line);
  border-radius: 10px;
  background: #fff;
  color: var(--brand);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition:
    background 0.15s ease,
    border-color 0.15s ease;
}

.sub-add:hover {
  border-color: #b9d4c7;
  background: var(--brand-tint);
}

.sub-add span {
  margin-right: 4px;
  font-size: 16px;
  vertical-align: -1px;
}
.test-reply {
  margin-top: 12px;
  padding: 12px;
  border-radius: 8px;
  background: #f5f7fa;
  border: 1px solid #e4e7ed;
  color: #1d2228;
  white-space: pre-wrap;
  font-size: 14px;
}

.test-loading {
  margin-top: 12px;
  padding: 10px 12px;
  border: 1px solid #d5eee8;
  border-radius: 8px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 12px;
  line-height: 1.55;
}
</style>

<style>
/* 弹窗通过 Teleport 挂到 body，使用唯一类名设置可滚动内容区。 */
.agent-dialog {
  display: flex;
  flex-direction: column;
  max-height: 92vh;
}

.agent-dialog .el-dialog__body {
  max-height: calc(92vh - 150px);
  overflow-y: auto;
}
</style>
