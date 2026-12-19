<template>
  <div class="hg-view mcp-page">
    <header class="page-head">
      <div>
        <h1>MCP 服务</h1>
        <p>连接外部工具，让技能与自定义智能体获得实时能力</p>
      </div>
      <div class="head-actions">
        <el-button :icon="Refresh" :loading="loading" @click="load">刷新</el-button>
      </div>
    </header>

    <section class="stats">
      <div class="stat">
        <div class="stat-label">服务总数</div>
        <div class="stat-value">{{ servers.length }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">远程服务</div>
        <div class="stat-value primary">{{ remoteCount }}</div>
      </div>
      <div class="stat">
        <div class="stat-label">本地进程</div>
        <div class="stat-value">{{ localCount }}</div>
      </div>
    </section>

    <section class="card mcp-panel">
      <div class="mcp-toolbar">
        <ListSearchBar :loading="loading" @search="searchFilters" @reset="resetFilters">
          <label class="list-query-field">
            <span>传输方式</span>
            <el-select v-model="transportFilter" class="list-query-select">
              <el-option value="all" label="全部方式" />
              <el-option value="http" label="HTTP" />
              <el-option value="sse" label="SSE" />
              <el-option value="stdio" label="stdio" />
            </el-select>
          </label>
          <label class="list-query-field">
            <span>服务</span>
            <el-input
              v-model="keyword"
              class="list-query-input"
              :prefix-icon="Search"
              clearable
              placeholder="搜索服务名称或地址"
              @keyup.enter="searchFilters"
            />
          </label>
        </ListSearchBar>
        <div class="mcp-toolbar-actions">
          <el-button
            v-if="auth.hasPermi('mcp:add')"
            type="primary"
            :icon="Plus"
            @click="openAdd"
          >
            接入新服务
          </el-button>
        </div>
      </div>

      <div class="mcp-list-head">
        <div class="mcp-list-title">已接入服务</div>
        <div class="mcp-list-count">{{ filteredServers.length }} 个</div>
      </div>

      <div v-if="pagedServers.length" class="mcp-table" :class="{ 'is-loading': loading }">
        <div class="mcp-row mcp-row-head">
          <span>服务名称</span>
          <span>传输方式</span>
          <span>服务地址 / 命令</span>
          <span>工具范围</span>
          <span>应用范围</span>
          <span>启用</span>
          <span>操作</span>
        </div>
        <div
          v-for="server in pagedServers"
          :key="server.id"
          class="mcp-row"
          :class="{ 'is-disabled': !server.enabled }"
        >
          <div class="mcp-name-cell">
            <span class="mcp-avatar">
              <el-icon><Connection /></el-icon>
            </span>
            <span class="mcp-name" :title="server.name">{{ server.name }}</span>
          </div>
          <span class="transport-pill" :class="`is-${server.transport}`">
            {{ transportLabel(server.transport) }}
          </span>
          <span class="mcp-endpoint" :title="maskedEndpoint(server)">{{ maskedEndpoint(server) }}</span>
          <span class="mcp-tools">{{ toolsLabel(server) }}</span>
          <span class="mcp-default">
            <el-tooltip
              :content="
                server.defaultTool
                  ? '默认对话会自动加载此 MCP'
                  : '仅自定义智能体可以使用'
              "
              placement="top"
            >
              <el-switch
                :model-value="server.defaultTool"
                :disabled="!auth.hasPermi('mcp:edit')"
                :loading="togglingDefaultServer === server.id"
                size="small"
                @change="onDefaultToolChange(server, $event)"
              />
            </el-tooltip>
          </span>
          <span class="mcp-enabled">
            <el-switch
              :model-value="server.enabled"
              :disabled="!auth.hasPermi('mcp:enabled')"
              :loading="togglingServer === server.id"
              size="small"
              @change="onEnabledChange(server, $event)"
            />
          </span>
          <div class="mcp-actions">
            <el-button
              v-if="auth.hasPermi('mcp:edit')"
              link
              type="primary"
              @click="openEdit(server)"
            >
              修改
            </el-button>
            <el-button
              v-if="auth.hasPermi('mcp:query')"
              link
              type="primary"
              @click="openDetails(server)"
            >
              详情
            </el-button>
            <el-button
              v-if="auth.hasPermi('mcp:query')"
              link
              @click="copyEndpoint(server)"
            >
              复制配置
            </el-button>
            <el-button
              v-if="auth.hasPermi('mcp:remove')"
              link
              type="danger"
              @click="doDelete(server)"
            >
              移除
            </el-button>
          </div>
        </div>
      </div>
      <div v-else class="mcp-empty">
        <el-icon><Connection /></el-icon>
        <span>{{ appliedKeyword || appliedTransportFilter !== 'all' ? '没有符合条件的 MCP 服务' : '还没有 MCP 服务' }}</span>
        <el-button
          v-if="!appliedKeyword && appliedTransportFilter === 'all' && auth.hasPermi('mcp:add')"
          type="primary"
          :icon="Plus"
          @click="openAdd"
        >
          接入第一个服务
        </el-button>
      </div>

      <ListPager
        v-if="filteredServers.length"
        v-model:page="page"
        v-model:limit="pageSize"
        :total="filteredServers.length"
      />
    </section>

    <el-dialog
      v-model="addVisible"
      :title="editingServer ? '修改 MCP 服务' : '接入新服务'"
      width="720px"
      class="mcp-add-dialog"
      append-to-body
    >
      <div class="mcp-form">
        <div class="mcp-form-grid">
          <label class="filter-field">
            <span>{{ editingServer ? '服务名称 · 不可修改' : '服务名称' }}</span>
            <el-input
              v-model="form.name"
              :disabled="Boolean(editingServer)"
              placeholder="例如：高德地图"
            />
          </label>
          <label class="filter-field">
            <span>传输方式</span>
            <el-select v-model="form.transport">
              <el-option label="HTTP · 流式远程服务" value="http" />
              <el-option label="SSE · 服务端推送" value="sse" />
              <el-option label="stdio · 本地进程" value="stdio" />
            </el-select>
          </label>
        </div>

        <template v-if="form.transport === 'stdio'">
          <label class="filter-field">
            <span>启动命令</span>
            <el-input
              v-model="form.command"
              class="mono-input"
              placeholder="npx -y @modelcontextprotocol/server-filesystem"
            />
          </label>
          <label class="filter-field">
            <span>启动参数 · 可选</span>
            <el-input v-model="form.args" class="mono-input" placeholder="逗号分隔，例如：D:\workspace" />
          </label>
        </template>

        <label v-else class="filter-field">
          <span>服务地址</span>
          <el-input
            v-model="form.url"
            class="mono-input"
            placeholder="https://example.com/mcp"
          />
        </label>

        <div v-if="form.transport !== 'stdio'" class="mcp-headers-field">
          <div class="mcp-headers-head">
            <div>
              <div class="mcp-headers-title">自定义请求头 · 可选</div>
              <div class="mcp-headers-hint">
                随连接测试和每次 MCP 请求发送，可用于 Authorization、API Key 或租户标识等参数。
              </div>
            </div>
            <el-button link type="primary" :icon="Plus" @click="addHeaderRow">
              添加参数
            </el-button>
          </div>
          <div v-if="headerRows.length" class="mcp-header-rows">
            <div v-for="header in headerRows" :key="header.id" class="mcp-header-row">
              <el-input
                v-model="header.name"
                maxlength="128"
                autocomplete="off"
                placeholder="名称，例如 Authorization"
              />
              <el-input
                v-model="header.value"
                type="password"
                show-password
                maxlength="4096"
                autocomplete="new-password"
                placeholder="参数值，例如 Bearer …"
              />
              <el-button link type="danger" @click="removeHeaderRow(header.id)">移除</el-button>
            </div>
          </div>
          <div v-else class="mcp-headers-empty">未配置自定义请求头</div>
        </div>

        <div class="mcp-scope-setting">
          <div class="scope-setting-copy">
            <div class="scope-setting-title">默认对话可用</div>
            <div class="scope-setting-hint">
              开启后普通对话会自动加载此 MCP；关闭后仅显式配置此服务的自定义智能体可以使用。
            </div>
          </div>
          <el-switch v-model="form.defaultTool" />
        </div>

        <label v-if="!testResult?.tools.length" class="filter-field">
          <span>启用工具 · 可选</span>
          <el-input v-model="form.enableTools" placeholder="逗号分隔，留空表示全部" />
        </label>

        <div class="mcp-discovery">
          <div class="mcp-discovery-head">
            <div>
              <div class="mcp-discovery-title">连接测试与工具发现</div>
              <div class="mcp-discovery-hint">
                保存前验证服务可用性，并读取它实际注册的工具
              </div>
            </div>
            <el-button
              v-if="auth.hasPermi('mcp:test')"
              plain
              type="primary"
              :icon="VideoPlay"
              :loading="testing"
              @click="testConnection"
            >
              {{ testing ? '正在读取工具' : '测试连接' }}
            </el-button>
          </div>

          <div v-if="testing" class="mcp-testing">
            <span class="testing-pulse"></span>
            正在建立 MCP 会话并读取工具列表，请稍候…
          </div>

          <div
            v-else-if="testResult"
            class="mcp-test-result"
            :class="testResult.ok ? 'is-success' : 'is-failed'"
          >
            <el-icon v-if="testResult.ok" class="test-result-icon">
              <CircleCheckFilled />
            </el-icon>
            <el-icon v-else class="test-result-icon">
              <CircleCloseFilled />
            </el-icon>
            <div class="test-result-copy">
              <div class="test-result-title">{{ testResult.message }}</div>
              <div class="test-result-meta">
                {{ testResult.serverName }} · {{ testResult.latencyMs }} ms
              </div>
            </div>
            <el-button link type="primary" @click="testConnection">重新测试</el-button>
          </div>

          <div v-if="testResult?.tools.length" class="mcp-tool-picker">
            <div class="tool-picker-head">
              <div class="tool-picker-title">
                发现工具
                <span>{{ testResult.tools.length }}</span>
              </div>
              <el-button link type="primary" @click="toggleAllTools">
                {{ allToolsSelected ? '清空选择' : '全选工具' }}
              </el-button>
            </div>
            <el-checkbox-group v-model="selectedTools" class="tool-options">
              <el-checkbox
                v-for="tool in testResult.tools"
                :key="tool.name"
                :value="tool.name"
                class="tool-option"
              >
                <span class="tool-option-main">
                  <span class="tool-option-title">{{ tool.title || tool.name }}</span>
                  <span v-if="tool.title && tool.title !== tool.name" class="tool-option-name">
                    {{ tool.name }}
                  </span>
                  <span v-if="tool.description" class="tool-option-desc">
                    {{ tool.description }}
                  </span>
                </span>
              </el-checkbox>
            </el-checkbox-group>
            <div class="tool-picker-foot">
              已选择 {{ selectedTools.length }} / {{ testResult.tools.length }} 个工具
            </div>
          </div>
        </div>

        <div class="form-tip">
          <strong>HTTP</strong> 适合高德地图、搜索等远程 MCP；<strong>stdio</strong>
          用于在沙箱内启动本地命令行服务。服务还必须在列表中启用后才能注册给智能体。
        </div>
      </div>
      <template #footer>
        <el-button @click="addVisible = false">取消</el-button>
        <el-button
          v-if="
            editingServer
              ? auth.hasPermi('mcp:edit')
              : auth.hasPermi('mcp:add')
          "
          type="primary"
          :loading="saving"
          @click="doAdd"
        >
          {{ editingServer ? '保存修改' : '添加服务' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="detailVisible"
      :title="detailServer ? `MCP 工具详情 · ${detailServer.name}` : 'MCP 工具详情'"
      width="720px"
      class="mcp-detail-dialog"
      append-to-body
    >
      <div v-if="detailServer" class="mcp-detail">
        <div class="detail-summary">
          <div class="detail-summary-item">
            <span>传输方式</span>
            <strong>{{ transportLabel(detailServer.transport) }}</strong>
          </div>
          <div class="detail-summary-item">
            <span>工具范围</span>
            <strong>{{ toolsLabel(detailServer) }}</strong>
          </div>
          <div class="detail-summary-item">
            <span>默认对话</span>
            <strong :class="{ 'is-on': detailServer.defaultTool }">
              {{ detailServer.defaultTool ? '自动加载' : '仅自定义智能体' }}
            </strong>
          </div>
          <div class="detail-summary-item detail-endpoint">
            <span>服务地址 / 命令</span>
            <strong :title="maskedEndpoint(detailServer)">{{ maskedEndpoint(detailServer) }}</strong>
          </div>
        </div>

        <div v-if="detailLoading" class="mcp-testing detail-loading">
          <span class="testing-pulse"></span>
          正在连接服务并读取全部工具，请稍候…
        </div>

        <div
          v-else-if="detailResult && !detailResult.ok"
          class="mcp-test-result is-failed detail-result"
        >
          <el-icon class="test-result-icon"><CircleCloseFilled /></el-icon>
          <div class="test-result-copy">
            <div class="test-result-title">{{ detailResult.message }}</div>
            <div class="test-result-meta">
              {{ detailResult.serverName }} · {{ detailResult.latencyMs }} ms
            </div>
          </div>
          <el-button link type="primary" @click="loadDetails">重新读取</el-button>
        </div>

        <template v-else-if="detailResult">
          <div class="detail-tools-head">
            <div>
              服务工具
              <span>{{ detailResult.tools.length }}</span>
            </div>
            <div class="detail-tools-note">
              连接耗时 {{ detailResult.latencyMs }} ms
            </div>
          </div>
          <div v-if="detailResult.tools.length" class="detail-tools">
            <div
              v-for="tool in detailResult.tools"
              :key="tool.name"
              class="detail-tool"
              :class="{ 'is-configured': isToolConfigured(detailServer, tool.name) }"
            >
              <div class="detail-tool-top">
                <div class="detail-tool-name">
                  <span>{{ tool.title || tool.name }}</span>
                  <code v-if="tool.title && tool.title !== tool.name">{{ tool.name }}</code>
                </div>
                <span
                  class="detail-tool-state"
                  :class="{ 'is-on': isToolConfigured(detailServer, tool.name) }"
                >
                  {{ isToolConfigured(detailServer, tool.name) ? '已配置' : '未配置' }}
                </span>
              </div>
              <p v-if="tool.description">{{ tool.description }}</p>
              <p v-else class="detail-tool-empty-desc">该工具未提供说明</p>
            </div>
          </div>
          <div v-else class="detail-empty">该服务当前没有注册任何工具。</div>
        </template>
      </div>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  CircleCheckFilled,
  CircleCloseFilled,
  Connection,
  Plus,
  Refresh,
  Search,
  VideoPlay,
} from '@element-plus/icons-vue'
import ListPager from '@/components/ListPager.vue'
import ListSearchBar from '@/components/ListSearchBar.vue'
import { useAuthStore } from '@/stores/auth'
import {
  addMcpServer,
  deleteMcpServer,
  getMcpServerTools,
  listMcpServers,
  setMcpServerDefaultTool,
  setMcpServerEnabled,
  testMcpServer,
  updateMcpServer,
  type McpServer,
  type McpTestResult,
} from '@/api/mcp'
import { extractErrorMessage } from '@/api/request'

const auth = useAuthStore()
const servers = ref<McpServer[]>([])
const loading = ref(false)
const saving = ref(false)
const testing = ref(false)
const togglingServer = ref<number | null>(null)
const togglingDefaultServer = ref<number | null>(null)
const keyword = ref('')
const transportFilter = ref('all')
const appliedKeyword = ref('')
const appliedTransportFilter = ref('all')
const page = ref(1)
const pageSize = ref(10)
const addVisible = ref(false)
const editingServer = ref<McpServer | null>(null)
const testResult = ref<McpTestResult | null>(null)
const selectedTools = ref<string[]>([])
const detailVisible = ref(false)
const detailLoading = ref(false)
const detailServer = ref<McpServer | null>(null)
const detailResult = ref<McpTestResult | null>(null)

interface HeaderRow {
  id: number
  name: string
  value: string
}

let nextHeaderRowId = 1
const headerRows = ref<HeaderRow[]>([])

const form = reactive({
  name: '',
  transport: 'http',
  command: '',
  args: '',
  url: '',
  enableTools: '',
  defaultTool: false,
})

const remoteCount = computed(
  () => servers.value.filter((server) => server.transport !== 'stdio').length,
)
const localCount = computed(
  () => servers.value.filter((server) => server.transport === 'stdio').length,
)
const allToolsSelected = computed(() => {
  const total = testResult.value?.tools.length ?? 0
  return total > 0 && selectedTools.value.length === total
})

const filteredServers = computed(() => {
  const query = appliedKeyword.value.trim().toLocaleLowerCase()
  return servers.value.filter((server) => {
    if (
      appliedTransportFilter.value !== 'all' &&
      server.transport !== appliedTransportFilter.value
    ) {
      return false
    }
    if (!query) return true
    return `${server.name} ${endpoint(server)}`
      .toLocaleLowerCase()
      .includes(query)
  })
})

const pagedServers = computed(() => {
  const start = (page.value - 1) * pageSize.value
  return filteredServers.value.slice(start, start + pageSize.value)
})

function transportLabel(transport: string) {
  if (transport === 'stdio') return 'stdio'
  if (transport === 'sse') return 'SSE'
  return 'HTTP'
}

function endpoint(server: McpServer) {
  if (server.transport === 'stdio') {
    return [server.command, server.args].filter(Boolean).join(' ') || '未配置启动命令'
  }
  return server.url || '未配置服务地址'
}

function maskedEndpoint(server: McpServer) {
  return endpoint(server).replace(
    /([?&](?:key|token|apikey|api_key|secret)=)[^&]+/gi,
    '$1••••',
  )
}

function toolsLabel(server: McpServer) {
  const count = (server.enableTools ?? '')
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean).length
  return count ? `${count} 个启用工具` : '启用全部工具'
}

async function load() {
  loading.value = true
  try {
    servers.value = await listMcpServers()
  } finally {
    loading.value = false
  }
}

function openAdd() {
  editingServer.value = null
  Object.assign(form, {
    name: '',
    transport: 'http',
    command: '',
    args: '',
    url: '',
    enableTools: '',
    defaultTool: false,
  })
  testResult.value = null
  selectedTools.value = []
  headerRows.value = []
  addVisible.value = true
}

function openEdit(server: McpServer) {
  editingServer.value = server
  Object.assign(form, {
    name: server.name,
    transport: server.transport,
    command: server.command ?? '',
    args: server.args ?? '',
    url: server.url ?? '',
    enableTools: server.enableTools ?? '',
    defaultTool: server.defaultTool,
  })
  testResult.value = null
  selectedTools.value = []
  headerRows.value = Object.entries(server.headers ?? {}).map(([name, value]) => ({
    id: nextHeaderRowId++,
    name,
    value,
  }))
  addVisible.value = true
}

function addHeaderRow() {
  if (headerRows.value.length >= 50) {
    ElMessage.warning('请求头不能超过 50 项')
    return
  }
  headerRows.value.push({ id: nextHeaderRowId++, name: '', value: '' })
}

function removeHeaderRow(id: number) {
  headerRows.value = headerRows.value.filter((header) => header.id !== id)
}

function buildHeaders(): { headers: Record<string, string>; error?: string } {
  const headers: Record<string, string> = {}
  const seen = new Set<string>()
  let count = 0
  for (const row of headerRows.value) {
    const name = row.name.trim()
    const value = row.value.trim()
    if (!name && !value) continue
    if (!name) return { headers, error: '请填写请求头名称，或移除空行' }
    if (!value) return { headers, error: `请填写请求头「${name}」的值` }
    if (name.length > 128) {
      return { headers, error: '请求头名称不能超过 128 个字符' }
    }
    if (!/^[!#$%&'*+.^_`|~0-9A-Za-z-]+$/.test(name)) {
      return { headers, error: `请求头名称「${name.slice(0, 40)}」格式不正确` }
    }
    if (value.length > 4096) {
      return { headers, error: `请求头「${name}」的值不能超过 4096 个字符` }
    }
    if (/[^\x20-\x7E\t]/.test(value)) {
      return {
        headers,
        error: `请求头「${name}」的值只能包含可见 ASCII 字符、空格或制表符`,
      }
    }
    const lowerName = name.toLowerCase()
    if (seen.has(lowerName)) {
      return { headers, error: `请求头「${name}」重复，名称不区分大小写` }
    }
    seen.add(lowerName)
    headers[name] = value
    count += 1
  }
  if (count > 50) {
    return { headers, error: '请求头不能超过 50 项' }
  }
  return { headers }
}

function validateForm() {
  if (!form.name.trim()) {
    ElMessage.warning('请填写服务名称')
    return false
  }
  if (form.transport === 'stdio' && !form.command.trim()) {
    ElMessage.warning('stdio 传输需要填写启动命令')
    return false
  }
  if (form.transport !== 'stdio' && !form.url.trim()) {
    ElMessage.warning('HTTP / SSE 传输需要填写服务地址')
    return false
  }
  if (form.transport !== 'stdio') {
    const { error } = buildHeaders()
    if (error) {
      ElMessage.warning(error)
      return false
    }
  }
  return true
}

function testPayload() {
  const isStdio = form.transport === 'stdio'
  return {
    name: form.name.trim(),
    transport: form.transport,
    command: isStdio ? form.command.trim() : '',
    args: isStdio ? form.args.trim() : '',
    url: isStdio ? '' : form.url.trim(),
    headers: isStdio ? {} : buildHeaders().headers,
  }
}

async function testConnection() {
  if (!validateForm()) return
  testing.value = true
  testResult.value = null
  selectedTools.value = []
  try {
    const result = await testMcpServer(testPayload())
    testResult.value = result
    if (result.ok && result.tools.length) {
      const manual = form.enableTools
        .split(',')
        .map((item) => item.trim())
        .filter(Boolean)
      const wanted = manual.length
        ? result.tools.filter((tool) => manual.includes(tool.name))
        : result.tools
      selectedTools.value = (wanted.length ? wanted : result.tools).map((tool) => tool.name)
    }
  } catch (error) {
    testResult.value = {
      ok: false,
      serverName: form.name.trim() || 'MCP 服务',
      toolCount: 0,
      tools: [],
      message: extractErrorMessage(error),
      latencyMs: 0,
    }
  } finally {
    testing.value = false
  }
}

function toggleAllTools() {
  if (!testResult.value?.tools.length) return
  selectedTools.value = allToolsSelected.value
    ? []
    : testResult.value.tools.map((tool) => tool.name)
}

function resolvedEnableTools() {
  const tools = testResult.value?.tools ?? []
  if (!testResult.value?.ok || !tools.length) {
    return form.enableTools.trim()
  }
  return selectedTools.value.length === tools.length ? '' : selectedTools.value.join(',')
}

async function doAdd() {
  if (!validateForm()) return
  if (testResult.value?.ok && testResult.value.tools.length && !selectedTools.value.length) {
    ElMessage.warning('请至少选择一个工具，或重新测试后全选')
    return
  }
  saving.value = true
  try {
    const payload = {
      ...testPayload(),
      enableTools: resolvedEnableTools(),
      defaultTool: form.defaultTool,
    }
    if (editingServer.value) {
      await updateMcpServer(editingServer.value.id, payload)
      ElMessage.success('MCP 服务已更新')
    } else {
      await addMcpServer(payload)
      ElMessage.success('MCP 服务已添加')
    }
    Object.assign(form, {
      name: '',
      command: '',
      args: '',
      url: '',
      enableTools: '',
      defaultTool: false,
    })
    testResult.value = null
    selectedTools.value = []
    headerRows.value = []
    editingServer.value = null
    addVisible.value = false
    await load()
    page.value = 1
  } finally {
    saving.value = false
  }
}

async function toggleEnabled(server: McpServer, enabled: boolean) {
  togglingServer.value = server.id
  try {
    const updated = await setMcpServerEnabled(server.id, enabled)
    server.enabled = updated.enabled
    ElMessage.success(
      enabled ? 'MCP 服务已启用，新建对话后将可使用' : 'MCP 服务已禁用，不再注册给智能体',
    )
  } catch {
    // 请求拦截器已展示错误。
  } finally {
    togglingServer.value = null
  }
}

function onEnabledChange(server: McpServer, value: string | number | boolean) {
  void toggleEnabled(server, Boolean(value))
}

async function toggleDefaultTool(server: McpServer, defaultTool: boolean) {
  togglingDefaultServer.value = server.id
  try {
    const updated = await setMcpServerDefaultTool(server.id, defaultTool)
    server.defaultTool = updated.defaultTool
    ElMessage.success(
      defaultTool
        ? '已设为默认工具，普通对话将自动加载'
        : '已取消默认工具，仅自定义智能体可显式使用',
    )
  } catch {
    // 请求拦截器已展示错误。
  } finally {
    togglingDefaultServer.value = null
  }
}

function onDefaultToolChange(server: McpServer, value: string | number | boolean) {
  void toggleDefaultTool(server, Boolean(value))
}

function isToolConfigured(server: McpServer, toolName: string) {
  const configured = (server.enableTools ?? '')
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
  return configured.length === 0 || configured.includes(toolName)
}

async function openDetails(server: McpServer) {
  detailServer.value = server
  detailResult.value = null
  detailVisible.value = true
  await loadDetails()
}

async function loadDetails() {
  if (!detailServer.value) return
  detailLoading.value = true
  detailResult.value = null
  try {
    detailResult.value = await getMcpServerTools(detailServer.value.id)
  } catch (error) {
    detailResult.value = {
      ok: false,
      serverName: detailServer.value.name,
      toolCount: 0,
      tools: [],
      message: extractErrorMessage(error),
      latencyMs: 0,
    }
  } finally {
    detailLoading.value = false
  }
}

async function doDelete(server: McpServer) {
  try {
    await ElMessageBox.confirm(`移除 MCP 服务「${server.name}」？`, '提示', {
      type: 'warning',
    })
  } catch {
    return
  }
  await deleteMcpServer(server.id)
  ElMessage.success('已移除')
  await load()
}

async function copyEndpoint(server: McpServer) {
  try {
    await navigator.clipboard.writeText(endpoint(server))
    ElMessage.success('配置已复制')
  } catch {
    ElMessage.warning('复制失败，请手动选择文本')
  }
}

function searchFilters() {
  appliedKeyword.value = keyword.value.trim()
  appliedTransportFilter.value = transportFilter.value
  page.value = 1
}

function resetFilters() {
  keyword.value = ''
  transportFilter.value = 'all'
  appliedKeyword.value = ''
  appliedTransportFilter.value = 'all'
  page.value = 1
}

watch(
  () => [
    form.name,
    form.transport,
    form.command,
    form.args,
    form.url,
    headerRows.value.map((header) => `${header.name}\u0000${header.value}`).join('\u0000'),
  ],
  () => {
    testResult.value = null
    selectedTools.value = []
  },
)

watch(
  () => filteredServers.value.length,
  () => {
    const maxPage = Math.max(1, Math.ceil(filteredServers.value.length / pageSize.value))
    if (page.value > maxPage) page.value = maxPage
  },
)

onMounted(load)
</script>

<style scoped>
.mcp-page {
  gap: 16px;
}

.mcp-panel {
  min-height: 540px;
  padding: 18px 20px 14px;
}

.mcp-toolbar {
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

.mcp-toolbar-actions {
  display: flex;
  gap: 8px;
  flex: none;
  margin-left: auto;
}

.mcp-list-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  margin: 18px 0 10px;
}

.mcp-list-title {
  color: var(--text-1);
  font-size: 14px;
  font-weight: 600;
}

.mcp-list-count {
  color: var(--text-3);
  font-size: 11.5px;
}

.mcp-table {
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 10px;
  transition: opacity 160ms ease;
}

.mcp-table.is-loading {
  opacity: 0.55;
}

.mcp-row {
  display: grid;
  grid-template-columns: 168px 82px minmax(160px, 1fr) 104px 66px 50px 182px;
  align-items: center;
  gap: 12px;
  min-height: 48px;
  padding: 0 14px;
  border-top: 1px solid var(--line-soft);
  color: var(--text-2);
  font-size: 12px;
}

.mcp-row:first-child {
  border-top: 0;
}

.mcp-row-head {
  min-height: 36px;
  background: var(--bg-page);
  color: var(--text-3);
  font-size: 11px;
  font-weight: 500;
}

.mcp-row:not(.mcp-row-head):hover {
  background: #fbfcfd;
}

.mcp-row.is-disabled:not(.mcp-row-head) {
  background: #fcfcfd;
}

.mcp-row.is-disabled .mcp-name,
.mcp-row.is-disabled .mcp-endpoint,
.mcp-row.is-disabled .mcp-tools {
  opacity: 0.52;
}

.mcp-name-cell {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.mcp-avatar {
  display: inline-grid;
  width: 30px;
  height: 30px;
  flex: none;
  place-items: center;
  border-radius: 8px;
  background: var(--brand-tint);
  color: var(--brand);
}

.mcp-name {
  overflow: hidden;
  color: var(--text-1);
  font-size: 12.5px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.transport-pill {
  width: fit-content;
  padding: 3px 8px;
  border-radius: 999px;
  font-size: 10.5px;
  font-weight: 600;
}

.transport-pill.is-http,
.transport-pill.is-sse {
  color: #0f766e;
  background: #ecfdf5;
}

.transport-pill.is-stdio {
  color: #6b7280;
  background: #f3f4f6;
}

.mcp-endpoint {
  overflow: hidden;
  color: var(--text-2);
  font-family: var(--hg-mono);
  font-size: 10.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mcp-tools {
  color: var(--text-3);
  font-size: 11.5px;
}

.mcp-enabled {
  display: flex;
  align-items: center;
  justify-content: flex-start;
}

.mcp-default {
  display: flex;
  align-items: center;
  justify-content: flex-start;
}

.mcp-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  white-space: nowrap;
}

.mcp-actions :deep(.el-button.is-link) {
  min-width: 0;
  height: auto;
  padding: 0;
}

.mcp-actions :deep(.el-button.is-link + .el-button.is-link) {
  margin-left: 0;
}

.mcp-empty {
  display: flex;
  min-height: 240px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 9px;
  border: 1px dashed var(--line);
  border-radius: 10px;
  color: var(--text-3);
  font-size: 12.5px;
}

.mcp-empty .el-icon {
  font-size: 30px;
}

.mcp-form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.mcp-form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.mcp-headers-field {
  display: flex;
  flex-direction: column;
  gap: 9px;
  padding: 12px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: #fcfdfd;
}

.mcp-headers-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}

.mcp-headers-title {
  color: var(--text-1);
  font-size: 12px;
  font-weight: 600;
}

.mcp-headers-hint {
  margin-top: 3px;
  color: var(--text-3);
  font-size: 10.5px;
  line-height: 1.5;
}

.mcp-header-rows {
  display: flex;
  flex-direction: column;
  gap: 7px;
}

.mcp-header-row {
  display: grid;
  grid-template-columns: minmax(150px, 0.8fr) minmax(200px, 1.2fr) auto;
  align-items: center;
  gap: 8px;
}

.mcp-header-row :deep(.el-input__wrapper) {
  font-family: var(--hg-mono);
}

.mcp-headers-empty {
  padding: 9px 10px;
  border: 1px dashed var(--line);
  border-radius: 7px;
  color: var(--text-3);
  font-size: 10.5px;
  text-align: center;
}

.mcp-scope-setting {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 18px;
  padding: 11px 12px;
  border: 1px solid #dcefe9;
  border-radius: 9px;
  background: var(--brand-tint);
}

.scope-setting-copy {
  min-width: 0;
}

.scope-setting-title {
  color: var(--text-1);
  font-size: 12px;
  font-weight: 600;
}

.scope-setting-hint {
  margin-top: 3px;
  color: var(--text-2);
  font-size: 10.5px;
  line-height: 1.5;
}

.mcp-discovery {
  display: flex;
  flex-direction: column;
  gap: 11px;
  padding: 13px;
  border: 1px solid var(--line);
  border-radius: 11px;
  background: linear-gradient(180deg, #fbfdfc 0%, #fff 100%);
}

.mcp-discovery-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.mcp-discovery-title {
  color: var(--text-1);
  font-size: 12.5px;
  font-weight: 600;
}

.mcp-discovery-hint {
  margin-top: 3px;
  color: var(--text-3);
  font-size: 11px;
}

.mcp-testing {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 10px 11px;
  border-radius: 8px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 11.5px;
}

.testing-pulse {
  width: 7px;
  height: 7px;
  flex: none;
  border-radius: 50%;
  background: var(--brand);
  box-shadow: 0 0 0 0 rgba(15, 118, 110, 0.32);
  animation: mcp-pulse 1.4s ease-out infinite;
}

.mcp-test-result {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 10px 11px;
  border: 1px solid;
  border-radius: 8px;
}

.mcp-test-result.is-success {
  border-color: #bbf7d0;
  background: #f0fdf7;
}

.mcp-test-result.is-failed {
  border-color: #fecaca;
  background: #fff6f5;
}

.test-result-icon {
  flex: none;
  font-size: 17px;
}

.mcp-test-result.is-success .test-result-icon {
  color: #059669;
}

.mcp-test-result.is-failed .test-result-icon {
  color: #dc2626;
}

.test-result-copy {
  min-width: 0;
  flex: 1;
}

.test-result-title {
  overflow-wrap: anywhere;
  color: var(--text-1);
  font-size: 11.5px;
  font-weight: 500;
}

.test-result-meta {
  margin-top: 2px;
  color: var(--text-3);
  font-size: 10.5px;
}

.mcp-tool-picker {
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 9px;
  background: #fff;
}

.tool-picker-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 9px 11px;
  border-bottom: 1px solid var(--line-soft);
}

.tool-picker-title {
  color: var(--text-2);
  font-size: 11.5px;
  font-weight: 600;
}

.tool-picker-title span {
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

.tool-options {
  display: flex;
  max-height: 218px;
  flex-direction: column;
  gap: 6px;
  overflow-y: auto;
  padding: 8px;
}

.tool-option {
  width: 100%;
  height: auto;
  margin: 0;
  padding: 8px 9px;
  border: 1px solid var(--line-soft);
  border-radius: 8px;
  transition:
    border-color 150ms ease,
    background-color 150ms ease;
}

.tool-option:hover {
  border-color: #c9e9e5;
  background: #fbfefd;
}

.tool-option.is-checked {
  border-color: #99d9d2;
  background: #f2fdfa;
}

.tool-option :deep(.el-checkbox__input) {
  margin-top: 1px;
}

.tool-option :deep(.el-checkbox__label) {
  display: block;
  width: 100%;
  min-width: 0;
  padding-left: 8px;
  line-height: 1.4;
  white-space: normal;
}

.tool-option-main {
  display: block;
  min-width: 0;
}

.tool-option-title {
  display: inline;
  color: var(--text-1);
  font-size: 11.5px;
  font-weight: 600;
}

.tool-option-name {
  margin-left: 6px;
  color: var(--brand);
  font-family: var(--hg-mono);
  font-size: 10px;
}

.tool-option-desc {
  display: block;
  margin-top: 3px;
  color: var(--text-3);
  font-size: 10.5px;
  line-height: 1.45;
}

.tool-picker-foot {
  padding: 7px 11px;
  border-top: 1px solid var(--line-soft);
  background: var(--bg-page);
  color: var(--text-3);
  font-size: 10.5px;
}

.form-tip {
  padding: 11px 12px;
  border: 1px solid var(--line);
  border-radius: 9px;
  background: var(--bg-page);
  color: var(--text-2);
  font-size: 11.5px;
  line-height: 1.65;
}

.form-tip strong {
  color: var(--text-1);
}

.mcp-detail {
  display: flex;
  flex-direction: column;
  gap: 13px;
}

.detail-summary {
  display: grid;
  grid-template-columns: 92px 130px 130px minmax(160px, 1fr);
  gap: 1px;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--line-soft);
}

.detail-summary-item {
  display: flex;
  min-width: 0;
  min-height: 58px;
  flex-direction: column;
  justify-content: center;
  gap: 5px;
  padding: 10px 12px;
  background: #fff;
}

.detail-summary-item span {
  color: var(--text-3);
  font-size: 10.5px;
}

.detail-summary-item strong {
  overflow: hidden;
  color: var(--text-1);
  font-size: 11.5px;
  font-weight: 600;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.detail-summary-item strong.is-on {
  color: var(--brand);
}

.detail-endpoint strong {
  font-family: var(--hg-mono);
  font-size: 10px;
  font-weight: 500;
}

.detail-loading {
  min-height: 54px;
}

.detail-result {
  min-height: 54px;
}

.detail-tools-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.detail-tools-head > div:first-child {
  color: var(--text-1);
  font-size: 12px;
  font-weight: 600;
}

.detail-tools-head > div:first-child span {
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

.detail-tools-note {
  color: var(--text-3);
  font-size: 10.5px;
}

.detail-tools {
  display: flex;
  max-height: 390px;
  flex-direction: column;
  gap: 7px;
  overflow-y: auto;
  padding: 1px;
}

.detail-tool {
  padding: 10px 11px;
  border: 1px solid var(--line-soft);
  border-radius: 9px;
  background: #fff;
}

.detail-tool.is-configured {
  border-color: #d5eee9;
  background: linear-gradient(90deg, #f8fefb 0%, #fff 72%);
}

.detail-tool-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
}

.detail-tool-name {
  min-width: 0;
  color: var(--text-1);
  font-size: 11.5px;
  font-weight: 600;
}

.detail-tool-name span {
  overflow-wrap: anywhere;
}

.detail-tool-name code {
  margin-left: 7px;
  color: var(--brand);
  font-family: var(--hg-mono);
  font-size: 9.5px;
  font-weight: 500;
}

.detail-tool-state {
  flex: none;
  padding: 2px 7px;
  border-radius: 999px;
  background: #f3f4f6;
  color: var(--text-3);
  font-size: 9.5px;
  font-weight: 600;
}

.detail-tool-state.is-on {
  background: var(--brand-tint);
  color: var(--brand);
}

.detail-tool p {
  margin: 5px 0 0;
  color: var(--text-2);
  font-size: 10.5px;
  line-height: 1.55;
}

.detail-tool .detail-tool-empty-desc {
  color: var(--text-3);
}

.detail-empty {
  display: grid;
  min-height: 130px;
  place-items: center;
  border: 1px dashed var(--line);
  border-radius: 10px;
  color: var(--text-3);
  font-size: 11.5px;
}

@keyframes mcp-pulse {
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

:global(.mcp-add-dialog) {
  max-width: calc(100vw - 32px);
}

:global(.mcp-add-dialog .el-dialog__body) {
  max-height: 72vh;
  overflow-y: auto;
}

:global(.mcp-detail-dialog) {
  max-width: calc(100vw - 32px);
}

:global(.mcp-detail-dialog .el-dialog__body) {
  max-height: 72vh;
  overflow-y: auto;
}

@media (max-width: 980px) {
  .mcp-toolbar {
    align-items: stretch;
    flex-wrap: wrap;
  }
  .mcp-toolbar-actions {
    margin-left: 0;
  }
  .mcp-table {
    overflow-x: auto;
  }
  .mcp-row {
    min-width: 930px;
  }
  .mcp-form-grid {
    grid-template-columns: 1fr;
  }
  .mcp-header-row {
    grid-template-columns: minmax(0, 1fr) auto;
  }
  .mcp-header-row > .el-input:nth-child(2) {
    grid-column: 1;
    grid-row: 2;
  }
  .mcp-header-row > .el-button {
    grid-column: 2;
    grid-row: 1;
  }
  .mcp-discovery-head {
    align-items: flex-start;
    flex-direction: column;
  }
  .detail-summary {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .detail-endpoint {
    grid-column: 1 / -1;
  }
}
</style>
