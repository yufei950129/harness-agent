<template>
  <div class="chat">
    <el-card shadow="never" class="chat-card">
      <template #header>
        <div class="chat-header">
          <span class="chat-title">Agent 对话</span>
          <el-tag size="small" type="info">{{ modelLabel }}</el-tag>
          <span class="demo-offer">
            <strong class="demo-promo-red">原价:1200元，促销现价:200元,源码打包交付,微信：wsw250311</strong>
            <span>，架构图：</span>
            <a href="/architecture" target="_blank" rel="noopener noreferrer">点击查看</a>
          </span>
          <div v-if="!reviewVisible" class="header-actions">
            <button
              v-if="digitalHumanEnabled"
              class="panel-toggle-btn digital-human-btn"
              :class="{ active: digitalHumanOpen }"
              type="button"
              :title="digitalHumanOpen ? '收起数字人' : '打开数字人'"
              aria-label="打开数字人"
              @click="toggleDigitalHuman"
            >
              <svg class="panel-toggle-icon" viewBox="0 0 20 20" fill="none" aria-hidden="true">
                <rect x="2.5" y="4" width="15" height="10.5" rx="2.4" stroke="currentColor" stroke-width="1.3" />
                <circle cx="10" cy="8.6" r="2" stroke="currentColor" stroke-width="1.3" />
                <path d="M6.7 12.7c.7-1.2 1.8-1.8 3.3-1.8s2.6.6 3.3 1.8" stroke="currentColor" stroke-width="1.3" stroke-linecap="round" />
              </svg>
            </button>
            <button
              class="panel-toggle-btn"
              type="button"
              title="打开右侧面板"
              @click="togglePanel"
            >
              <svg class="panel-toggle-icon" viewBox="0 0 20 20" fill="none" aria-hidden="true">
                <rect x="2.5" y="3.5" width="15" height="13" rx="2.5" stroke="currentColor" stroke-width="1.3" />
                <path d="M8 3.5V16.5" stroke="currentColor" stroke-width="1.3" />
              </svg>
            </button>
          </div>
        </div>
      </template>

      <div ref="bodyRef" class="chat-body" @scroll.passive="onChatBodyScroll">
        <el-empty
          v-if="messages.length === 0 && !streaming"
          description="输入消息开始对话"
          :image-size="80"
        />

        <div
          v-for="(msg, i) in messages"
          :key="i"
          class="msg-row"
          :class="[msg.role, { 'codex-process': msg.role === 'assistant' && msg.timeline?.length }]"
        >
          <span v-if="msg.role === 'assistant'" class="assistant-avatar" aria-hidden="true">
            <MiniCompanionAvatar
              :variant="assistantCompanionVariant"
              :label="assistantCompanionName"
              :speaking="companionSpeaking && speakingMessageIndex === i"
            />
          </span>
          <div class="msg-stack">
            <div
              v-if="msg.role === 'assistant' && msg.durationMs"
              class="msg-meta"
              :class="{ clickable: hasProcess(msg) }"
              @click="hasProcess(msg) && toggleThinking(msg)"
            >
              <span>用时 {{ formatElapsed(msg.durationMs) }}</span>
              <el-icon v-if="hasProcess(msg)" class="thinking-chevron" :class="{ expanded: msg.thinkingExpanded }">
                <ArrowDown />
              </el-icon>
            </div>
            <!-- 展示可回看的深度思考、可见进度说明与工具活动。 -->
            <div
              v-if="msg.thinkingExpanded && msg.timeline?.length"
              class="process-panel process-timeline-panel"
            >
              <TurnTimeline
                :entries="msg.timeline"
                :user-opened-keys="msg.expandedTimelineGroups"
                @user-open-change="(key, open) => setMessageToolGroupOpen(msg, key, open)"
              />
            </div>
            <div class="bubble" :class="{ 'has-rich-block': msg.role === 'assistant' && hasRichBlock(msg.content) }">
              <div
                v-if="msg.role === 'assistant'"
                class="markdown-body"
                v-html="renderMarkdown(msg.content)"
              ></div>
              <template v-else>
                <img v-if="msg.image" :src="msg.image" class="msg-image" alt="绘图" />
                <span v-if="msg.content">{{ msg.content }}</span>
                <div v-if="msg.attachments?.length" class="msg-attachments">
                  <div
                    v-for="file in msg.attachments"
                    :key="`${file.name}-${file.size}`"
                    class="msg-attachment"
                  >
                    <img
                      v-if="file.preview"
                      :src="file.preview"
                      class="msg-attachment-thumb"
                      :alt="file.name"
                    />
                    <span v-else class="msg-attachment-badge">{{ fileTypeLabel(file.name) }}</span>
                    <span class="msg-attachment-name" :title="file.name">{{ file.name }}</span>
                  </div>
                </div>
              </template>
            </div>

            <div
              v-if="msg.role === 'assistant' && msg.citations?.length"
              class="answer-citations"
            >
              <div class="answer-citations-label">引用文档</div>
              <div class="answer-citation-list">
                <el-tooltip
                  v-for="citation in msg.citations"
                  :key="`${citation.knowledgeBaseId}-${citation.documentId}`"
                  :content="citation.excerpt || `文档片段 ${citation.chunkIndex + 1}`"
                  placement="top"
                  :show-after="220"
                >
                  <button
                    type="button"
                    class="answer-citation-chip"
                    @click="openCitation(citation)"
                  >
                    <el-icon><Document /></el-icon>
                    <span>{{ citation.documentName }}</span>
                  </button>
                </el-tooltip>
              </div>
            </div>

            <div
              v-if="msg.role === 'assistant' && (msg.artifacts?.length || msg.editedFiles?.length)"
              class="result-cards"
            >
              <div v-for="a in msg.artifacts" :key="a.path" class="artifact-card">
                <div class="artifact-icon">
                  <el-icon><Document /></el-icon>
                </div>
                <div class="artifact-info">
                  <div class="artifact-name">{{ fileName(a.path) }}</div>
                  <div class="artifact-type">{{ artifactType(a.path) }}</div>
                </div>
                <div class="artifact-actions">
                  <el-button size="small" @click="openArtifactDefault(a)">打开</el-button>
                  <el-dropdown trigger="click">
                    <el-button size="small">
                      打开方式
                      <el-icon class="el-icon--right"><ArrowDown /></el-icon>
                    </el-button>
                    <template #dropdown>
                      <el-dropdown-menu>
                        <el-dropdown-item v-if="canOnlineEdit(a)" @click="editArtifact(a)">
                          LibreOffice 在线编辑
                        </el-dropdown-item>
                        <el-dropdown-item @click="previewArtifact(a, true)">快速预览</el-dropdown-item>
                        <el-dropdown-item @click="onArtifactDownload(a)">下载</el-dropdown-item>
                        <el-dropdown-item
                          v-if="auth.hasPermi('my:document:list') && auth.hasPermi('chat:file:read')"
                          :disabled="!a.artifactId || Boolean(savingArtifactPath)"
                          @click="onSaveToMyDocuments(a)"
                        >
                          {{ savingArtifactPath === a.path ? '保存中…' : '保存至我的文档' }}
                        </el-dropdown-item>
                      </el-dropdown-menu>
                    </template>
                  </el-dropdown>
                </div>
              </div>

              <div v-if="msg.editedFiles?.length" class="edit-summary">
                <div class="edit-head">
                  <div class="edit-head-left">
                    <span class="edit-title">已编辑 {{ msg.editedFiles.length }} 个文件</span>
                    <span class="edit-total">
                      <em class="add">+{{ msg.editAdded }}</em>
                      <em class="del">-{{ msg.editRemoved }}</em>
                    </span>
                  </div>
                  <el-button link size="small" @click="openFirstEdit(msg)">
                    审核
                  </el-button>
                </div>
                <div
                  v-for="c in msg.editedFiles"
                  :key="c.path"
                  class="edit-row"
                  @click="openReviewFor(c)"
                >
                  <span class="edit-path">{{ displayPath(c.path) }}</span>
                  <span class="edit-stat">
                    <em class="add">+{{ c.added }}</em>
                    <em class="del">-{{ c.removed }}</em>
                  </span>
                </div>
              </div>
            </div>

            <button
              v-if="msg.role === 'assistant' && msg.allArtifacts?.length"
              class="artifacts-link"
              type="button"
              @click="openArtifacts(msg)"
            >
              查看所有产物 ({{ msg.allArtifacts.length }})
              <el-icon><ArrowRight /></el-icon>
            </button>
            <div v-if="msg.role === 'assistant'" class="message-footer">
              <div class="message-actions">
                <button class="message-action" type="button" title="复制回答" @click="copyMessage(msg)">
                  <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
                    <rect x="8" y="8" width="11" height="11" rx="2" stroke="currentColor" stroke-width="1.7" />
                    <path d="M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" />
                  </svg>
                </button>
                <button
                  class="message-action"
                  :class="{ active: msg.feedback === 'up' }"
                  type="button"
                  title="回答有帮助"
                  @click="setMessageFeedback(msg, 'up')"
                >
                  <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
                    <path d="M7 10.5 11.2 4c.4-.7 1.4-.4 1.7.3l.2.6-.9 4.1h6.1a2 2 0 0 1 1.9 2.5l-1.6 6.1a2.4 2.4 0 0 1-2.3 1.8H8.5a1.5 1.5 0 0 1-1.5-1.5v-7.4Z" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round" />
                    <path d="M7 10.5H4.5v7.9H7" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round" />
                  </svg>
                </button>
                <button
                  class="message-action"
                  :class="{ active: msg.feedback === 'down' }"
                  type="button"
                  title="回答没有帮助"
                  @click="setMessageFeedback(msg, 'down')"
                >
                  <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
                    <path d="m7 13.5 4.2 6.5c.4.7 1.4.4 1.7-.3l.2-.6-.9-4.1h6.1a2 2 0 0 0 1.9-2.5l-1.6-6.1a2.4 2.4 0 0 0-2.3-1.8H8.5A1.5 1.5 0 0 0 7 6.1v7.4Z" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round" />
                    <path d="M7 13.5H4.5V5.6H7" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round" />
                  </svg>
                </button>
                <button
                  class="message-action"
                  :class="{ active: speakingMessageIndex === i }"
                  type="button"
                  :title="speakingMessageIndex === i ? '停止朗读' : '朗读回答'"
                  @click="toggleSpeakMessage(msg, i)"
                >
                  <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
                    <path d="M4 9.5v5h3l4.5 3.5v-12L7 9.5H4Z" stroke="currentColor" stroke-width="1.7" stroke-linejoin="round" />
                    <path d="M15 9a4.2 4.2 0 0 1 0 6M17.8 6.2a8 8 0 0 1 0 11.6" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" />
                  </svg>
                </button>
                <button
                  class="message-action"
                  type="button"
                  title="重新生成"
                  :disabled="streaming"
                  @click="regenerateMessage(i)"
                >
                  <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
                    <path d="M19 8a8 8 0 1 0 1 6" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" />
                    <path d="M19 3.8V8h-4.2" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" />
                  </svg>
                </button>
              </div>
              <div class="message-footer-meta">
                <span class="message-model">{{ modelLabel }}</span>
                <time
                  v-if="msg.timestamp"
                  class="message-time"
                  :datetime="new Date(msg.timestamp).toISOString()"
                  :title="new Date(msg.timestamp).toLocaleString('zh-CN')"
                >
                  {{ formatMessageTime(msg.timestamp) }}
                </time>
              </div>
            </div>
          </div>
        </div>

        <div v-if="streaming" class="msg-row assistant" :class="{ 'codex-process': streamTimeline.length }"
        >
          <span class="assistant-avatar is-executing" aria-hidden="true">
            <MiniCompanionAvatar :variant="assistantCompanionVariant" :label="assistantCompanionName" />
          </span>
          <div class="msg-stack">
            <div class="msg-meta streaming-meta">
              <span class="meta-spinner" aria-hidden="true"></span>
              <span v-if="cancelRequested">正在取消，等待当前操作安全终止…</span>
              <span v-else>用时 {{ formatElapsed(streamElapsedMs) }}</span>
            </div>
            <div
              v-if="cancelRequested && nativeToolBlockers.length"
              class="cancel-blocker"
            >
              <span>有 {{ nativeToolBlockers.length }} 个工具调用结果无法确认，取消正在等待核实。</span>
              <el-button
                size="small"
                type="warning"
                plain
                :loading="reconcilingNativeTool"
                @click="reconcileNativeToolBlockers"
              >
                核实并结清
              </el-button>
            </div>
            <div v-if="streamTimeline.length" class="live-timeline-panel">
              <TurnTimeline
                :entries="streamTimeline"
                :active="streaming"
                :has-visible-text="streamText.trim().length > 0"
                :user-opened-keys="streamUserOpenedGroups"
                @user-open-change="setStreamToolGroupOpen"
              />
            </div>
            <div
              v-if="streamText"
              class="bubble streaming-bubble"
              :class="{ 'has-rich-block': hasRichBlock(streamText) }"
            >
              <div class="markdown-body" v-html="renderMarkdown(streamText, { streaming: true })"></div>
            </div>
            <div v-if="streamCitations.length" class="answer-citations streaming-citations">
              <div class="answer-citations-label">引用文档</div>
              <div class="answer-citation-list">
                <el-tooltip
                  v-for="citation in streamCitations"
                  :key="`${citation.knowledgeBaseId}-${citation.documentId}`"
                  :content="citation.excerpt || `文档片段 ${citation.chunkIndex + 1}`"
                  placement="top"
                  :show-after="220"
                >
                  <button
                    type="button"
                    class="answer-citation-chip"
                    @click="openCitation(citation)"
                  >
                    <el-icon><Document /></el-icon>
                    <span>{{ citation.documentName }}</span>
                  </button>
                </el-tooltip>
              </div>
            </div>
            <div
              v-if="!streamText && !toolStatus && !streamTimeline.length"
              class="thinking-wait"
              role="status"
              aria-live="polite"
            >
              <span class="thinking-wait-shimmer">正在思考</span>
            </div>
          </div>
        </div>
      </div>

      <div
        class="chat-input"
        :class="{ 'is-dragging': dragActive }"
        @dragenter.prevent="dragActive = true"
        @dragover.prevent
        @dragleave.self="dragActive = false"
        @drop.prevent="onDropFiles"
        @paste="onComposerPaste"
      >
        <div class="composer-bar">
          <el-dropdown
            ref="plusDropdownRef"
            trigger="click"
            popper-class="composer-plus-popper"
            @command="onPlusCommand"
            @visible-change="onPlusVisibleChange"
          >
            <el-button
              size="small"
              :icon="Plus"
              circle
              :loading="importingMyDocuments"
              title="添加文件或更多功能"
            />
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item class="attach-parent">
                  <el-popover
                    v-model:visible="attachPopoverVisible"
                    trigger="hover"
                    placement="right-start"
                    :show-after="60"
                    :hide-after="120"
                    :width="190"
                    popper-class="attach-submenu-popper"
                  >
                    <template #reference>
                      <div
                        class="plus-menu-item attach-parent-content"
                        @click.stop="attachPopoverVisible = !attachPopoverVisible"
                      >
                        <el-icon class="plus-menu-icon"><Paperclip /></el-icon>
                        <span class="plus-menu-label">添加文件</span>
                        <el-icon class="plus-menu-arrow" aria-hidden="true"><ArrowRight /></el-icon>
                      </div>
                    </template>
                    <div class="attach-submenu-list" @click.stop>
                      <button
                        type="button"
                        class="attach-submenu-item"
                        :disabled="!canUploadLocalFile"
                        :title="canUploadLocalFile ? '选择电脑上的文件' : '当前账号没有上传附件权限'"
                        @click.stop="chooseLocalFile"
                      >
                        <el-icon><UploadFilled /></el-icon>
                        <span>本地文件</span>
                      </button>
                      <button
                        type="button"
                        class="attach-submenu-item"
                        :disabled="!canUseMyDocuments"
                        :title="canUseMyDocuments ? '从我的文档选择文件' : '需要我的文档列表、打开和附件上传权限'"
                        @click.stop="openMyDocumentPicker"
                      >
                        <el-icon><Folder /></el-icon>
                        <span>我的文档</span>
                      </button>
                    </div>
                  </el-popover>
                </el-dropdown-item>
                <el-dropdown-item command="files">
                  <span class="plus-menu-item">
                    <el-icon class="plus-menu-icon"><ChatDotRound /></el-icon>
                    <span class="plus-menu-label">引用对话中的文件</span>
                  </span>
                </el-dropdown-item>
                <el-dropdown-item command="draw">
                  <span class="plus-menu-item">
                    <el-icon class="plus-menu-icon"><Picture /></el-icon>
                    <span class="plus-menu-label">绘图</span>
                  </span>
                </el-dropdown-item>
                <el-dropdown-item v-if="chatAgentOptions.length" divided>
                  <el-popover
                    v-model:visible="agentPopoverVisible"
                    trigger="hover"
                    placement="right-start"
                    :show-after="60"
                    :hide-after="120"
                    :width="250"
                    popper-class="agent-submenu-popper"
                  >
                    <template #reference>
                      <div
                        class="plus-menu-item agent-parent-content"
                        @click.stop="agentPopoverVisible = !agentPopoverVisible"
                      >
                        <el-icon class="plus-menu-icon"><User /></el-icon>
                        <span class="plus-menu-label">智能体</span>
                        <el-icon class="plus-menu-arrow" aria-hidden="true"><ArrowRight /></el-icon>
                      </div>
                    </template>
                    <div class="agent-submenu-list" @click.stop>
                      <button
                        v-for="agent in chatAgentOptions"
                        :key="agent.id"
                        type="button"
                        class="knowledge-submenu-item"
                        :class="{ selected: sessionAgentId === agent.id }"
                        @click.stop="selectChatAgent(agent.id)"
                      >
                        <span class="agent-submenu-name" :title="agent.name">{{ agent.name }}</span>
                        <span v-if="sessionAgentId === agent.id" class="knowledge-check">✓</span>
                      </button>
                    </div>
                  </el-popover>
                </el-dropdown-item>
                <el-dropdown-item v-else divided disabled>
                  <span class="plus-menu-item">
                    <el-icon class="plus-menu-icon"><User /></el-icon>
                    <span class="plus-menu-label">智能体（暂无）</span>
                  </span>
                </el-dropdown-item>
                <el-dropdown-item
                  v-if="knowledgeBaseOptions.length"
                  class="knowledge-parent"
                >
                  <el-popover
                    v-model:visible="knowledgePopoverVisible"
                    trigger="hover"
                    placement="right-start"
                    :show-after="60"
                    :hide-after="120"
                    :width="220"
                    popper-class="knowledge-submenu-popper"
                  >
                    <template #reference>
                      <div
                        class="plus-menu-item knowledge-parent-content"
                        @click.stop="knowledgePopoverVisible = !knowledgePopoverVisible"
                      >
                        <el-icon class="plus-menu-icon"><Reading /></el-icon>
                        <span class="plus-menu-label">知识库</span>
                        <el-icon class="plus-menu-arrow" aria-hidden="true"><ArrowRight /></el-icon>
                      </div>
                    </template>
                    <div class="knowledge-submenu-list" @click.stop>
                      <button
                        v-for="kb in knowledgeBaseOptions"
                        :key="`knowledge-${kb.id}`"
                        type="button"
                        class="knowledge-submenu-item"
                        :class="{ selected: selectedKnowledgeBaseId === kb.id }"
                        @click.stop="selectKnowledgeBase(kb.id)"
                      >
                        <span class="knowledge-submenu-name" :title="kb.name">{{ kb.name }}</span>
                        <span v-if="selectedKnowledgeBaseId === kb.id" class="knowledge-check">✓</span>
                      </button>
                    </div>
                  </el-popover>
                </el-dropdown-item>
                <el-dropdown-item v-else disabled>
                  <span class="plus-menu-item">
                    <el-icon class="plus-menu-icon"><Reading /></el-icon>
                    <span class="plus-menu-label">知识库（暂无）</span>
                  </span>
                </el-dropdown-item>
                <el-dropdown-item command="goal">
                  <span class="plus-menu-item">
                    <el-icon class="plus-menu-icon"><Aim /></el-icon>
                    <span class="plus-menu-label">目标</span>
                  </span>
                </el-dropdown-item>
                <el-dropdown-item command="plan">
                  <span class="plus-menu-item">
                    <el-icon class="plus-menu-icon"><SetUp /></el-icon>
                    <span class="plus-menu-label">计划模式</span>
                  </span>
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <el-button
            size="small"
            :icon="Paperclip"
            circle
            title="上传图片或文件"
            aria-label="上传图片或文件"
            @click="openAttachmentPicker"
          />
          <el-button
            size="small"
            :icon="Microphone"
            circle
            class="voice-input-button"
            :class="{ 'is-listening': voiceRequesting || voiceListening || voiceTranscribing }"
            :loading="voiceTranscribing"
            :disabled="!canUseVoiceInput || voiceTranscribing"
            :title="
              voiceTranscribing
                ? '正在识别语音'
                : voiceRequesting
                  ? '等待麦克风权限，点击取消'
                : voiceListening
                  ? '停止录音并识别'
                  : '语音输入'
            "
            :aria-label="voiceListening ? '停止录音并识别' : voiceRequesting ? '取消等待麦克风权限' : '语音输入'"
            @click="toggleVoiceInput"
          />
          <span v-if="sessionWorkspace" class="ws-chip">
            <el-icon><Folder /></el-icon>
            {{ sessionWorkspaceName }}
          </span>
          <span
            v-if="sandboxInfo"
            class="sandbox-chip"
            :class="{ enabled: sandboxInfo.enabled }"
            :title="
              sandboxInfo.enabled
                ? `沙箱类型：${sandboxInfo.type}，镜像：${sandboxInfo.image}，网络：${sandboxInfo.network}`
                : '当前为本地文件系统执行'
            "
          >
            {{ sandboxInfo.enabled ? `沙箱：${sandboxInfo.type}` : '本地执行' }}
          </span>
          <span
            v-if="selectedKnowledgeBase"
            class="flag-chip clickable kb-chip"
            title="点击移除知识库"
            @click="clearKnowledgeBase"
          >
            知识库：{{ selectedKnowledgeBase.name }} ✕
          </span>
          <span
            v-if="sessionPlanMode"
            class="flag-chip clickable"
            title="点击关闭计划模式"
            @click="togglePlanMode()"
          >
            计划模式 ✕
          </span>
          <span
            v-if="sessionGoal"
            class="flag-chip clickable"
            title="点击修改目标"
            @click="openGoalDialog()"
          >
            目标：{{ sessionGoal }}
          </span>
          <span
            v-if="sessionAgentName"
            class="flag-chip clickable"
            title="点击移除智能体，恢复默认"
            @click="clearChatAgent"
          >
            智能体：{{ sessionAgentName }} ✕
          </span>
          <div class="composer-right">
            <el-icon class="perm-icon"><Warning /></el-icon>
            <el-select
              v-model="sessionPermission"
              size="small"
              class="perm-select"
              @change="onPermissionChange"
            >
              <el-option
                v-for="p in permissions"
                :key="p.id"
                :label="p.label"
                :value="p.id"
              />
            </el-select>
          </div>
        </div>
        <div v-if="pendingAttachments.length" class="pending-files">
          <div
            v-for="item in pendingAttachments"
            :key="item.id"
            class="pending-file"
            :title="item.file.name"
          >
            <img
              v-if="item.preview"
              :src="item.preview"
              class="pending-file-thumb"
              :alt="item.file.name"
            />
            <span v-else class="pending-file-badge">{{ fileTypeLabel(item.file.name) }}</span>
            <span class="pending-file-info">
              <span class="pending-file-name">{{ item.file.name }}</span>
              <span class="pending-file-size">{{ formatBytes(item.file.size) }}</span>
            </span>
            <button
              type="button"
              class="pending-file-remove"
              title="移除附件"
              aria-label="移除附件"
              @click="removePendingAttachment(item.id)"
            >
              ×
            </button>
          </div>
        </div>
        <div v-if="pendingImage" class="pending-image">
          <img :src="pendingImage" class="pending-thumb" alt="待插入的绘图" />
          <el-button link type="danger" size="small" @click="pendingImage = ''">移除</el-button>
        </div>
        <div v-if="mentionOpen && mentionFiles.length" class="mention-list">
          <div
            v-for="(f, i) in mentionFiles"
            :key="f.rel"
            class="mention-item"
            :class="{ active: i === mentionIndex }"
            @click="pickMention(f)"
          >
            <el-icon><Document /></el-icon>
            <span class="mention-rel">{{ f.rel }}</span>
          </div>
        </div>
        <el-input
          v-model="input"
          type="textarea"
          :rows="3"
          resize="none"
          placeholder="输入消息，可上传图片或文件；输入 @ 可引用工作区文件"
          @keydown.enter.exact.prevent="onEnter"
          @keydown.down.prevent="onArrow(1)"
          @keydown.up.prevent="onArrow(-1)"
          @keydown.esc="mentionOpen = false"
        />
        <input
          ref="attachmentInput"
          class="attachment-input"
          type="file"
          multiple
          @change="onAttachmentPicked"
        />
        <div class="chat-actions">
          <span
            v-if="voiceError || voiceRequesting || voiceListening || voiceTranscribing"
            class="voice-input-indicator"
            :class="{
              'is-error': voiceError && !voiceRequesting && !voiceListening && !voiceTranscribing,
            }"
            role="status"
          >
            <i aria-hidden="true"></i>
            {{
              voiceTranscribing
                ? '正在识别语音…'
                : voiceRequesting
                  ? '请在浏览器地址栏允许使用麦克风…'
                  : voiceListening
                    ? `正在聆听语音输入（已录 ${voiceElapsedSeconds} 秒，音量 ${voiceInputLevel}%），说“发送”自动发送`
                    : voiceError
            }}
          </span>
          <el-button
            v-if="streaming && !cancelRequested"
            :loading="steering"
            :disabled="!input.trim() || !auth.hasPermi('agent:chat:send') || voiceBusy"
            @click="steerCurrentTurn"
          >
            补充说明
          </el-button>
          <el-button
            v-if="streaming && !cancelRequested"
            :loading="queueing"
            :disabled="!canQueue || !auth.hasPermi('agent:chat:send')"
            @click="queueCurrentTask"
          >
            排队任务
          </el-button>
          <el-button
            v-if="streaming"
            type="danger"
            plain
            :loading="cancelling || cancelRequested"
            :disabled="!auth.hasPermi('agent:chat:send') || cancelRequested"
            @click="cancelCurrentTurn"
          >
            {{ cancelRequested ? '取消中' : '取消' }}
          </el-button>
          <el-button
            type="primary"
            :loading="streaming || uploading"
            :disabled="!canSend || !auth.hasPermi('agent:chat:send')"
            @click="send"
          >
            {{ streaming ? '处理中' : uploading ? '上传中' : '发送' }}
          </el-button>
        </div>
      </div>
    </el-card>

    <div v-if="reviewVisible" class="splitter" @mousedown="startResize"></div>

    <aside
      v-if="reviewVisible"
      ref="panelRef"
      class="review-panel"
      :style="{ width: reviewWidth + 'px' }"
    >
      <div v-if="!isPanelEmpty" class="panel-toolbar">
        <div class="panel-toolbar-title">
          <span>{{ panelTitle }}</span>
          <span v-if="panelMode === 'artifacts'" class="panel-counter">
            {{ panelArtifacts.length }} 个文件
          </span>
        </div>
        <div class="panel-toolbar-actions">
          <button
            v-if="activeTab"
            class="panel-icon-btn"
            type="button"
            title="下载当前文件"
            @click="downloadActiveArtifact"
          >
            <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
              <path d="M11 3h6v6" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" />
              <path d="M17 3l-7.5 7.5" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" />
              <path d="M15 12v4.5a.5.5 0 0 1-.5.5h-11a.5.5 0 0 1-.5-.5v-11a.5.5 0 0 1 .5-.5H8" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </button>
          <button
            class="panel-icon-btn"
            type="button"
            :title="panelFullscreen ? '退出全屏' : '进入全屏'"
            @click="toggleFullscreen"
          >
            <svg v-if="panelFullscreen" viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path d="M4 14H10V20" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" />
              <path d="M20 10H14V4" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" />
              <path d="M14 10L20 4" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" />
              <path d="M3 21L10 14" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" />
            </svg>
            <svg v-else viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path d="M15 3H21V9" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" />
              <path d="M9 21H3V15" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" />
              <path d="M21 3L14 10" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" />
              <path d="M3 21L10 14" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" />
            </svg>
          </button>
          <button
            class="panel-icon-btn"
            type="button"
            title="收起面板"
            @click="reviewVisible = false"
          >
            <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
              <rect x="2.5" y="3.5" width="15" height="13" rx="2.5" stroke="currentColor" stroke-width="1.4" />
              <path d="M8 3.5V16.5" stroke="currentColor" stroke-width="1.4" />
            </svg>
          </button>
        </div>
      </div>

      <div v-else class="browser-toolbar">
        <div class="browser-nav" aria-hidden="true">
          <span class="browser-icon-btn">
            <svg viewBox="0 0 20 20" fill="none">
              <path d="M12.5 4.5 7 10l5.5 5.5" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </span>
          <span class="browser-icon-btn">
            <svg viewBox="0 0 20 20" fill="none">
              <path d="m7.5 4.5 5.5 5.5-5.5 5.5" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </span>
        </div>
        <div class="browser-address" aria-label="搜索或输入网址">搜索或输入网址</div>
        <div class="browser-actions">
          <span class="browser-icon-btn" aria-hidden="true">
            <svg viewBox="0 0 20 20" fill="none">
              <path d="M15.6 7.3A6.2 6.2 0 1 0 16 11" stroke="currentColor" stroke-width="1.45" stroke-linecap="round" />
              <path d="M15.8 3.9v3.8h-3.8" stroke="currentColor" stroke-width="1.45" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </span>
          <button
            class="panel-icon-btn browser-close-btn"
            type="button"
            title="收起面板"
            @click="reviewVisible = false"
          >
            <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
              <rect x="2.5" y="3.5" width="15" height="13" rx="2.5" stroke="currentColor" stroke-width="1.4" />
              <path d="M8 3.5V16.5" stroke="currentColor" stroke-width="1.4" />
            </svg>
          </button>
        </div>
      </div>

      <!-- 多文件标签栏：同一面板里并排打开多个文件，点标签切换 -->
      <div v-if="panelMode === 'files' && panelTabs.length" class="preview-tabs">
        <div
          v-for="(tab, i) in panelTabs"
          :key="tab.path"
          class="preview-tab"
          :class="{ active: i === activeTabIndex }"
          :title="tab.path"
          @click="activeTabIndex = i"
        >
          <span class="preview-tab-name">{{ fileName(tab.path) }}</span>
          <button
            class="preview-tab-close"
            type="button"
            title="关闭"
            @click.stop="closePanelTab(i)"
          >
            <svg viewBox="0 0 12 12" fill="none" aria-hidden="true">
              <path d="M3 3l6 6M9 3l-6 6" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" />
            </svg>
          </button>
        </div>
      </div>

      <template v-if="panelMode === 'files'">
        <div v-if="!activeTab" class="browser-empty">
          <svg class="browser-empty-icon" viewBox="0 0 64 64" fill="none" aria-hidden="true">
            <rect x="7.5" y="18.5" width="49" height="33" rx="7" stroke="currentColor" stroke-width="1.7" />
            <path d="M23 18.5v-5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v5" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" />
            <path d="M24 44v-9l5.5 3.2 2.5-7.2 2.5 7.2 5.5-3.2v9c-5.1 2.1-11 2.1-16 0Z" fill="currentColor" />
          </svg>
          <p>输入网址，或打开对话中的链接</p>
        </div>
        <!-- 代码改动：直接展示 diff -->
        <pre v-else-if="activeTab.mode === 'diff'" class="review-diff"><span v-for="(line, i) in diffLines" :key="i" :class="lineClass(line)">{{ line }}</span></pre>
        <!-- 文件预览 -->
        <div v-else class="preview-body">
          <div
            v-if="activeTab.loading && activeTab.kind !== 'collabora'"
            class="preview-loading"
          >
            {{
              activeTab.kind === 'office'
                ? '正在生成预览…（首次打开需要转换，请稍候）'
                : '正在加载预览…'
            }}
          </div>
          <template v-if="activeTab.kind === 'collabora'">
            <iframe
              v-if="activeTab.collaboraFrameName"
              class="preview-frame collabora-frame"
              :name="activeTab.collaboraFrameName"
              :title="`${fileName(activeTab.path)} - LibreOffice 在线编辑`"
              allow="clipboard-read; clipboard-write; fullscreen"
              allowfullscreen
              @load="onCollaboraFrameLoad(activeTab)"
            />
            <div v-if="activeTab.loading" class="preview-loading preview-loading-overlay">
              <div>
                <strong>正在启动 LibreOffice 在线编辑…</strong>
                <p>首次加载需要启动文档服务，请稍候</p>
              </div>
            </div>
          </template>
          <iframe
            v-else-if="activeTab.kind === 'frame'"
            class="preview-frame"
            :src="activeTab.url"
            title="预览"
          />
          <iframe
            v-else-if="activeTab.kind === 'srcdoc'"
            class="preview-frame"
            :srcdoc="activeTab.html"
            sandbox=""
            title="预览"
          />
          <img
            v-else-if="activeTab.kind === 'image'"
            class="preview-image"
            :src="activeTab.url"
            :alt="fileName(activeTab.path)"
          />
          <video
            v-else-if="activeTab.kind === 'video'"
            class="preview-video"
            :src="activeTab.url"
            controls
            playsinline
            preload="metadata"
          >
            当前浏览器不支持播放该视频格式。
          </video>
          <div
            v-else-if="activeTab.kind === 'markdown'"
            class="preview-doc"
            v-html="activeTab.html"
          ></div>
          <pre v-else-if="activeTab.kind === 'text'" class="preview-text">{{ activeTab.text }}</pre>
          <div v-else class="preview-fallback">
            <el-icon class="preview-fallback-icon"><Document /></el-icon>
            <p>该格式暂不支持内嵌预览</p>
            <div class="preview-fallback-actions">
              <el-button size="small" @click="downloadActiveArtifact">下载</el-button>
            </div>
          </div>
        </div>
      </template>

      <template v-else-if="panelMode === 'artifacts'">
        <div class="artifact-list">
          <div
            v-for="a in panelArtifacts"
            :key="a.path"
            class="artifact-item"
            @click="openArtifactItem(a)"
          >
            <el-icon class="artifact-item-icon"><Document /></el-icon>
            <div class="artifact-item-info">
              <div class="artifact-item-name" :title="a.path">{{ fileName(a.path) }}</div>
              <div class="artifact-item-meta">{{ artifactType(a.path) }}</div>
            </div>
            <el-button link size="small" @click.stop="previewArtifact(a)">预览</el-button>
            <el-button
              v-if="canOnlineEdit(a)"
              link
              size="small"
              @click.stop="editArtifact(a)"
            >
              编辑
            </el-button>
          </div>
        </div>
      </template>
    </aside>

    <el-dialog v-model="goalDialogVisible" title="设置目标" width="440px">
      <el-input
        v-model="goalInput"
        type="textarea"
        :rows="3"
        placeholder="描述你希望这个会话持续追求的目标"
      />
      <template #footer>
        <el-button @click="goalDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="saveGoal">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="interactionDialogVisible"
      title="需要人工处理"
      width="620px"
      append-to-body
    >
      <div class="pending-interactions">
        <div
          v-for="item in pendingInteractions"
          :key="item.id"
          class="pending-interaction"
        >
          <div class="pending-interaction-head">
            <strong>{{ item.kind === 'confirmation' ? '审批请求' : '人工工具结果' }}</strong>
            <span>{{ item.id }}</span>
          </div>
          <pre class="pending-interaction-call">{{ compactInteractionCall(item.call) }}</pre>
          <div v-if="item.kind === 'confirmation'" class="pending-interaction-actions">
            <el-button
              type="success"
              :loading="interactionSubmitting === item.id"
              @click="respondApproval(item, true)"
            >
              同意
            </el-button>
            <el-button
              type="danger"
              plain
              :loading="interactionSubmitting === item.id"
              @click="respondApproval(item, false)"
            >
              拒绝
            </el-button>
          </div>
          <div v-else class="pending-tool-response">
            <el-input
              v-model="interactionTexts[item.id]"
              type="textarea"
              :rows="4"
              placeholder="输入人工工具执行结果"
            />
            <div class="pending-tool-actions">
              <el-checkbox v-model="interactionErrors[item.id]">结果表示错误</el-checkbox>
              <el-button
                type="primary"
                :loading="interactionSubmitting === item.id"
                @click="respondToolResult(item)"
              >
                提交结果
              </el-button>
            </div>
          </div>
        </div>
        <div v-if="!pendingInteractions.length" class="pending-empty">
          当前没有待处理交互。
        </div>
      </div>
    </el-dialog>

    <el-dialog
      v-model="citationDialogVisible"
      :title="citationDocumentTitle"
      width="min(920px, 94vw)"
      top="6vh"
      append-to-body
      destroy-on-close
    >
      <div v-loading="citationDocumentLoading" class="citation-document">
        <div v-if="citationDocumentMeta" class="citation-document-meta">
          <span>知识库 #{{ citationDocumentMeta.knowledgeBaseId }}</span>
          <span>共 {{ citationDocumentChunks.length }} 个文本片段</span>
          <span v-if="citationDocumentMeta.excerpt" class="citation-document-match">
            本次引用片段 {{ citationDocumentMeta.chunkIndex + 1 }}
          </span>
        </div>
        <div v-if="citationDocumentError" class="citation-document-empty">
          <el-icon><Document /></el-icon>
          <span>{{ citationDocumentError }}</span>
        </div>
        <div v-else-if="citationDocumentChunks.length" class="citation-chunk-list">
          <article
            v-for="chunk in citationDocumentChunks"
            :key="chunk.chunkIndex"
            class="citation-chunk-card"
            :class="{ 'is-cited': chunk.chunkIndex === citationDocumentMeta?.chunkIndex }"
          >
            <header>
              <span>片段 {{ chunk.chunkIndex + 1 }}</span>
              <span v-if="chunk.chunkIndex === citationDocumentMeta?.chunkIndex">回答引用</span>
            </header>
            <pre>{{ chunk.content }}</pre>
          </article>
        </div>
        <div
          v-else-if="!citationDocumentLoading"
          class="citation-document-empty"
        >
          <el-icon><Document /></el-icon>
          <span>该文档没有可展示的文本片段</span>
        </div>
      </div>
      <template #footer>
        <el-button type="primary" @click="citationDialogVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <DrawingDialog v-model="drawVisible" @insert="onDrawInsert" />
    <MyDocumentPickerDialog
      v-model="myDocumentPickerVisible"
      :max-selectable="remainingAttachmentSlots"
      :excluded-keys="pendingAttachmentKeys"
      @confirm="addMyDocumentsToChat"
    />

    <DigitalHumanPanel
      v-if="digitalHumanEnabled"
      ref="digitalHumanRef"
      :visible="digitalHumanOpen"
      :label="assistantCompanionName + '数字人'"
      @close="closeDigitalHuman"
      @speaking="onDigitalHumanSpeaking"
    />

  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Aim,
  ArrowDown,
  ArrowRight,
  ChatDotRound,
  Document,
  Folder,
  Microphone,
  Paperclip,
  Picture,
  Plus,
  Reading,
  SetUp,
  UploadFilled,
  User,
  Warning,
} from '@element-plus/icons-vue'
import {
  followDurableTurn,
  streamAgentChat,
  type AgentEventData,
} from '@/api/agent'
import { extractErrorMessage, request } from '@/api/request'
import { uploadAttachment, type UploadedAttachment } from '@/api/attachment'
import { listChanges, type FileChange } from '@/api/change'
import {
  getSessionMeta,
  listPermissions,
  updateAgent,
  updateGoal,
  updatePermission,
  updatePlanMode,
  type PermissionOption,
} from '@/api/session'
import { listCustomAgents, type CustomAgent } from '@/api/customAgent'
import { getTrajectory } from '@/api/trajectory'
import {
  artifactContentPath,
  artifactPreviewPath,
  downloadArtifact,
  listSessionFiles,
  type WorkspaceFile,
} from '@/api/fs'
import {
  fetchMyDocumentBlob,
  saveArtifactToMyDocuments,
  type MyDocument,
} from '@/api/myDocument'
import { renderMarkdown } from '@/utils/markdown'
import { FULLSCREEN_MESSAGE_KEY, HEIGHT_MESSAGE_KEY } from '@/utils/htmlBlock'
import DrawingDialog from '@/components/DrawingDialog.vue'
import DigitalHumanPanel from '@/components/DigitalHumanPanel.vue'
import MyDocumentPickerDialog from '@/components/MyDocumentPickerDialog.vue'
import MiniCompanionAvatar from '@/components/MiniCompanionAvatar.vue'
import TurnTimeline from '@/components/TurnTimeline.vue'
import {
  legacyProcessTimeline,
  normalizeProcessTimeline,
  type ProcessTimelineEntry,
} from '@/utils/processTimeline'
import { getSandboxInfo, type SandboxInfo } from '@/api/sandbox'
import { getModelConfig, type ModelConfig } from '@/api/model'
import { isDigitalHumanEnabled } from '@/api/digitalHuman'
import {
  getCollaboraConfig,
  openCollaboraSession,
  type CollaboraLaunch,
} from '@/api/collabora'
import {
  listKnowledgeDocumentChunks,
  listKnowledgeBases,
  type KnowledgeBase,
  type KnowledgeCitation,
  type KnowledgeDocumentChunk,
} from '@/api/knowledgeBase'
import { useHarnessStore } from '@/stores/harness'
import { useAuthStore } from '@/stores/auth'
import {
  desktopNotificationsAllowed,
  notificationSettings,
  notifyDesktop,
} from '@/composables/notifications'
import { registerVoiceInputAdapter, useVoiceInput } from '@/composables/voiceInput'
import { useMiniCompanion } from '@/composables/miniCompanion'
import {
  controlDurableTurn,
  getDurableTurn,
  getDurableTurnProgressView,
  listDurableInteractions,
  reconcileDurableCancelledTool,
  respondDurableTool,
  submitDurableTurn,
  type DurableInteraction,
  type DurableTurnBlocker,
} from '@/api/durable'
import {
  beginDurableAction,
  completeDurableAction,
} from '@/utils/durableActions'

interface ChatMessage {
  role: 'user' | 'assistant'
  content: string
  image?: string
  attachments?: ChatMessageAttachment[]
  timestamp?: number
  durationMs?: number
  thinking?: string
  thinkingExpanded?: boolean
  /** 「已完成」展开后，思考正文再点一次才展开（二级折叠）。 */
  thinkingTextExpanded?: boolean
  artifacts?: FileChange[]
  editedFiles?: FileChange[]
  /** 本轮产生的全部文件（交付物 + 脚本 + 其它改动），供「查看所有产物」使用。 */
  allArtifacts?: FileChange[]
  editAdded?: number
  editRemoved?: number
  steps?: LoopStep[]
  timeline?: ProcessTimelineEntry[]
  expandedTimelineGroups?: string[]
  citations?: KnowledgeCitation[]
  feedback?: 'up' | 'down'
}

interface PendingAttachment {
  id: string
  file: File
  preview?: string
}

interface ChatMessageAttachment {
  name: string
  size: number
  preview?: string
  mimeType?: string
  relativePath?: string
  attachmentId?: string
}

interface LoopStep {
  id: number
  kind: 'model' | 'tool' | 'confirm'
  title: string
  toolCallId?: string
  toolName?: string
  args?: string
  result?: string
  status?: 'running' | 'done' | 'error'
  expanded?: boolean
  /** 行尾的次要信息，如 token 用量、文件路径摘要。 */
  note?: string
}

const route = useRoute()
const harness = useHarnessStore()
const auth = useAuthStore()
const bodyRef = ref<HTMLElement>()
const messages = ref<ChatMessage[]>([])
const input = ref('')
const {
  listening: voiceListening,
  requesting: voiceRequesting,
  transcribing: voiceTranscribing,
  error: voiceError,
  elapsedSeconds: voiceElapsedSeconds,
  inputLevel: voiceInputLevel,
  startVoiceInput,
  stopVoiceInput,
  cancelVoiceInput,
} = useVoiceInput()
const unregisterVoiceAdapter = registerVoiceInputAdapter({
  getText: () => input.value,
  setText: (text) => {
    input.value = text
  },
  onSendCommand: (text) => {
    if (!auth.hasPermi('agent:chat:send')) {
      ElMessage.warning('当前账号没有发送消息权限')
      return false
    }
    if (!text.trim() && pendingAttachments.value.length === 0 && !pendingImage.value) {
      ElMessage.warning('没有可发送的内容')
      return false
    }
    if (streaming.value || uploading.value) {
      ElMessage.warning('当前对话正在处理中，语音内容已保留在输入框')
      return false
    }
    void nextTick(() => {
      void send()
    })
    return true
  },
})
const streaming = ref(false)
const uploading = ref(false)
const dragActive = ref(false)
const attachmentInput = ref<HTMLInputElement>()
const pendingAttachments = ref<PendingAttachment[]>([])
const trackedObjectUrls = new Set<string>()
/** 流式过程中已消耗的时间（毫秒），每秒刷新一次，驱动「已处理 Ns」。 */
const streamElapsedMs = ref(0)
let streamElapsedTimer = 0
let interactionPollTimer = 0
let interactionSyncInFlight = false
let durableResumeInFlight = false
/** 每次切换/创建会话递增，异步响应只能回写其所属会话代次。 */
let activeSessionRevision = 0
let interactionSyncRevision = 0
let durableResumeRevision = 0
let previousPendingInteractionCount = 0
let terminalTurnHandled = ''
let terminalRefreshTimers: number[] = []
const streamText = ref('')
const streamThinking = ref('')
const streamSteps = ref<LoopStep[]>([])
const streamCitations = ref<KnowledgeCitation[]>([])
const streamTimeline = ref<ProcessTimelineEntry[]>([])
const streamUserOpenedGroups = ref<string[]>([])
const speakingMessageIndex = ref<number | null>(null)
let speechPlaybackSession = 0
const { activeCompanion, companionSpeaking, setCompanionSpeaking } = useMiniCompanion()
const assistantCompanionVariant = computed(() => activeCompanion.value?.variant ?? 'fatfish')
const assistantCompanionName = computed(() => activeCompanion.value?.name ?? '肥鱼')
const digitalHumanEnabled = isDigitalHumanEnabled()
const digitalHumanOpen = ref(false)
const digitalHumanRef = ref<{
  speak: (text: string, interrupt?: boolean) => Promise<void>
  stop: () => Promise<void>
  connect: () => Promise<void>
  disconnect: () => void
} | null>(null)
const toolStatus = ref('')
const citationDialogVisible = ref(false)
const citationDocumentLoading = ref(false)
const citationDocumentMeta = ref<KnowledgeCitation | null>(null)
const citationDocumentChunks = ref<KnowledgeDocumentChunk[]>([])
const citationDocumentError = ref('')
const citationDocumentTitle = computed(() =>
  citationDocumentMeta.value
    ? `引用文档 · ${citationDocumentMeta.value.documentName}`
    : '引用文档',
)
let stepSeq = 0
let pendingThinking = ''
let thinkingFlushTimer = 0
let pendingAnswerText = ''
let answerFlushTimer = 0
let activeThinkingEntry: ProcessTimelineEntry | null = null
/** 仅当用户停留在聊天区底部时，流式更新才自动跟随滚动。 */
let autoFollowOutput = true
let scrollBottomFrame = 0
const BOTTOM_FOLLOW_THRESHOLD = 72
const controller = ref<AbortController | null>(null)
const sessionId = ref('')
const changes = ref<FileChange[]>([])
const selectedSeq = ref(0)
const autoPreviewState = {
  active: false,
  sessionId: '',
  baselineSeq: 0,
  startedAt: 0,
  openedPaths: new Set<string>(),
}
let autoPreviewStopTimer = 0
const reviewVisible = ref(true)
const reviewWidth = ref(380)
const permissions = ref<PermissionOption[]>([])
const sessionPermission = ref('BYPASS')
const sessionWorkspace = ref('')
const sessionWorkspaceLabel = ref('')
const mentionOpen = ref(false)
const mentionFiles = ref<WorkspaceFile[]>([])
const mentionIndex = ref(0)
const sessionPlanMode = ref(false)
const planModeSaving = ref(false)
const sessionGoal = ref('')
const goalDialogVisible = ref(false)
const goalInput = ref('')
const drawVisible = ref(false)
const attachPopoverVisible = ref(false)
const myDocumentPickerVisible = ref(false)
const importingMyDocuments = ref(false)
const pendingImage = ref('')
const customAgents = ref<CustomAgent[]>([])
const knowledgeBaseOptions = ref<KnowledgeBase[]>([])
const selectedKnowledgeBaseId = ref(0)
const knowledgePopoverVisible = ref(false)
const agentPopoverVisible = ref(false)
const plusDropdownRef = ref<{ handleClose?: () => void }>()
const sessionAgentId = ref<number | null>(null)
const durableThreadId = ref('main')
const durableTurnId = ref('')
const steering = ref(false)
const cancelling = ref(false)
const cancelRequested = ref(false)
const nativeToolBlockers = ref<DurableTurnBlocker[]>([])
const reconcilingNativeTool = ref(false)
const queueing = ref(false)
const interactionDialogVisible = ref(false)
const pendingInteractions = ref<DurableInteraction[]>([])
const interactionTexts = ref<Record<string, string>>({})
const interactionErrors = ref<Record<string, boolean>>({})
const interactionSubmitting = ref('')
/** 已成功答复但 Worker 尚未消费的交互，短暂屏蔽旧轮询结果，避免弹窗重新出现。 */
const locallyResolvedInteractions = new Map<string, Set<string>>()
const sandboxInfo = ref<SandboxInfo | null>(null)
/** Durable 已提交 cursor 与已处理 eventId 的会话级缓存。 */
const durableCursors = new Map<string, string>()
const durableEventIds = new Map<string, Set<string>>()

const currentConfig = ref<ModelConfig>({ provider: 'deepseek', modelName: '', baseUrl: '' })
const canUploadLocalFile = computed(() => auth.hasPermi('chat:attachment:upload'))
const canUseMyDocuments = computed(
  () =>
    auth.hasPermi('my:document:list') &&
    auth.hasPermi('my:document:open') &&
    auth.hasPermi('chat:attachment:upload'),
)

const modelLabel = computed(() => {
  return currentConfig.value.modelName
    ? `统一模型 · ${currentConfig.value.modelName}`
    : '统一模型'
})

const hasSendContent = computed(
  () =>
    !!input.value.trim() ||
    pendingAttachments.value.length > 0 ||
    !!pendingImage.value,
)
const voiceBusy = computed(
  () => voiceRequesting.value || voiceListening.value || voiceTranscribing.value,
)
const canSend = computed(
  () => hasSendContent.value && !streaming.value && !uploading.value && !voiceBusy.value,
)
const canUseVoiceInput = computed(() => auth.hasPermi('chat:voice:transcribe'))
const canQueue = computed(
  () =>
    !!input.value.trim() &&
    pendingAttachments.value.length === 0 &&
    !pendingImage.value &&
    streaming.value &&
    !uploading.value &&
    !queueing.value &&
    !voiceBusy.value,
)

const sessionWorkspaceName = computed(() => {
  const path = sessionWorkspace.value
  if (!path) return ''
  if (sessionWorkspaceLabel.value) return sessionWorkspaceLabel.value
  const normalized = normalizeWorkspacePath(path)
  const group = harness.groups.find(
    (item) => normalizeWorkspacePath(item.workspaceDir) === normalized,
  )
  if (group) return group.name
  if (
    normalized === 'workspace' ||
    normalized.endsWith('/workspace') ||
    normalized.endsWith('/.agentscope/workspace')
  ) {
    return '默认工作区'
  }
  const trimmed = path.replace(/[\\/]+$/, '')
  const idx = Math.max(trimmed.lastIndexOf('\\'), trimmed.lastIndexOf('/'))
  const base = idx >= 0 ? trimmed.slice(idx + 1) || trimmed : trimmed
  return /^[0-9a-f]{8}-[0-9a-f-]{20,}$/i.test(base) ? '工作空间' : base
})

function normalizeWorkspacePath(path: string) {
  return (path || '')
    .replace(/\\/g, '/')
    .replace(/\/+$/, '')
    .toLocaleLowerCase()
}

const sessionAgentName = computed(() => {
  if (!sessionAgentId.value) return ''
  return (
    customAgents.value.find((a) => a.id === sessionAgentId.value)?.name ?? `#${sessionAgentId.value}`
  )
})

const chatAgentOptions = computed(() =>
  customAgents.value.filter(
    (agent) => !agent.subagent || agent.id === sessionAgentId.value,
  ),
)

const selectedKnowledgeBase = computed(
  () =>
    knowledgeBaseOptions.value.find(
      (item) => item.id === selectedKnowledgeBaseId.value,
    ) ?? null,
)


/** 打开或收起右侧面板。 */
function togglePanel() {
  reviewVisible.value = !reviewVisible.value
  // 打开面板时只自动展示真正的交付物；过程脚本不主动出现在右侧。
  if (reviewVisible.value && !panelTabs.value.length) {
    const latestArtifact = [...changes.value]
      .reverse()
      .find((change) => isArtifactPath(change.path) && !isNoisePath(change.path))
    if (latestArtifact) void previewArtifact(latestArtifact)
  }
}

const artifactExtensions = new Set([
  'pptx',
  'ppt',
  'docx',
  'doc',
  'xlsx',
  'xls',
  'pdf',
  'png',
  'jpg',
  'jpeg',
  'gif',
  'svg',
  'mp4',
  'm4v',
  'webm',
  'mov',
  'ogv',
  'ogg',
  'mp3',
  'zip',
  'html',
  'htm',
  'md',
  'csv',
])

function extensionOf(path: string) {
  const name = path.split(/[\\/]/).pop() ?? path
  const dot = name.lastIndexOf('.')
  return dot >= 0 ? name.slice(dot + 1).toLowerCase() : ''
}

function isArtifactPath(path: string) {
  const name = path.split(/[\\/]/).pop() ?? path
  if (name.startsWith('~$')) return false
  return artifactExtensions.has(extensionOf(path))
}

/** 判断是否为运行时内部文件（索引、会话日志等），这类不算产物。 */
function isNoisePath(path: string) {
  const normalized = path.replace(/\\/g, '/')
  const name = normalized.split('/').pop() ?? normalized
  if (name.startsWith('~$')) return true
  if (normalized.includes('/.index/') || normalized.includes('/sessions/')) return true
  if (/\.(jsonl|log)$/i.test(name)) return true
  return false
}

/** 任务过程里由模型自己写的脚本 / 临时文件，属于手段而不是交付物。 */
const SCRIPT_EXTENSIONS = new Set(['py', 'js', 'mjs', 'cjs', 'ts', 'sh', 'bash', 'ps1', 'bat', 'rb', 'php', 'pl'])
/** 无论上下文都能确定是临时的命名（下划线前缀是业界通用的「草稿」约定）。 */
const SCRATCH_ALWAYS_RE = /^(_|tmp|temp|scratch|debug|probe)/i
/** 只有当本轮已有成品交付时，才认定这些是过程脚本。 */
const SCRATCH_WHEN_DELIVERED_RE = /^(verify|check|test|try|demo|sample|inspect|validate)/i

/**
 * 是否是「过程文件」：模型为了完成本次任务临时写的脚本、探针文件。
 *
 * <p>判断要看上下文：只有本轮已经产出了真正的交付文件（pptx/docx/pdf/图片等）时，
 * 脚本类才认定为过程文件；如果本轮的成果本身就是代码，脚本必须照常展示
 * ——否则用户让写测试时，`test_xxx.py` 会被误吞。</p>
 */
function isScratchFile(path: string, hasDeliverable: boolean) {
  const name = path.replace(/\\/g, '/').split('/').pop() ?? path
  const base = name.replace(/\.[^.]+$/, '')
  const ext = extensionOf(path)
  if (SCRATCH_ALWAYS_RE.test(base)) return true
  if (!hasDeliverable) return false
  // 已有成品交付：脚本、以及 make_/build_/gen_ 这类生成器都不再展示
  if (SCRIPT_EXTENSIONS.has(ext)) return true
  if (SCRATCH_WHEN_DELIVERED_RE.test(base)) return true
  return /^(make|build|gen|generate|create|export|convert|run|add|fix)/i.test(base)
}

function dedupeArtifacts(list: FileChange[]) {
  const map = new Map<string, FileChange>()
  const storedScore = (item: FileChange) => (item.artifactId ? 0 : 1)
  const score = (path: string) => {
    const normalized = path.replace(/\\/g, '/')
    const isAbsolute =
      /^[a-zA-Z]:\//.test(normalized) || normalized.startsWith('/') || normalized.startsWith('//')
    // 优先真实存在的绝对路径（能直接打开/下载），其次是导出目录里的绝对路径，
    // 最后才是轨迹里的相对文件名（需要后端在工作区里解析）。
    if (isAbsolute && !normalized.includes('/.agentscope/')) return 0
    if (isAbsolute) return 1
    return 2
  }
  for (const item of list) {
    const name = fileName(item.path).toLowerCase()
    const current = map.get(name)
    if (
      !current ||
      storedScore(item) < storedScore(current) ||
      (storedScore(item) === storedScore(current) &&
        score(item.path) < score(current.path)) ||
      score(item.path) < score(current.path) ||
      (score(item.path) === score(current.path) && item.path.length < current.path.length)
    ) {
      map.set(name, item)
    }
  }
  return [...map.values()].sort((a, b) => a.seq - b.seq)
}

function aggregateByPath(list: FileChange[]) {
  const map = new Map<string, FileChange>()
  for (const item of list) {
    const current = map.get(item.path)
    if (!current) {
      map.set(item.path, { ...item })
    } else {
      map.set(item.path, {
        ...current,
        seq: Math.max(current.seq, item.seq),
        timestamp: Math.max(current.timestamp, item.timestamp),
        added: current.added + item.added,
        removed: current.removed + item.removed,
        diff: item.diff || current.diff,
      })
    }
  }
  return [...map.values()].sort((a, b) => a.seq - b.seq)
}

function assignResultCards() {
  const list = messages.value
  if (!list.length) return

  let taskStart = 0
  for (let i = 0; i < list.length; i += 1) {
    const message = list[i]
    if (message.role === 'user') {
      taskStart = message.timestamp ?? 0
      continue
    }
    if (message.role !== 'assistant') continue

    const nextAt = nextUserTimestamp(list, i)
    // 最后一次回复可能仍在等待沙箱释放和文件导出，不能再用固定 15 秒截断，
    // 否则晚到的 PPT/PDF 会被漏掉，生成脚本反而被误判成交付物。
    const taskEnd = nextAt ?? Number.POSITIVE_INFINITY
    const taskChanges = taskStart
      ? changes.value.filter(
          (change) =>
            change.timestamp >= taskStart - 1_000 && change.timestamp <= taskEnd,
        )
      : []

    message.artifacts = dedupeArtifacts(
      taskChanges.filter((change) => isArtifactPath(change.path)),
    )
    // 本轮是否产出了真正的交付文件（文档/图片/音视频）。
    // 有的话，模型自己写的生成脚本、校验脚本都算过程产物，不展示给用户。
    const hasDeliverable = taskChanges.some((change) => isArtifactPath(change.path))
    message.editedFiles = aggregateByPath(
      taskChanges.filter(
        (change) =>
          !isArtifactPath(change.path) &&
          !!change.diff &&
          (change.added > 0 || change.removed > 0) &&
          !isScratchFile(change.path, hasDeliverable),
      ),
    )
    message.editAdded = message.editedFiles.reduce((sum, change) => sum + change.added, 0)
    message.editRemoved = message.editedFiles.reduce((sum, change) => sum + change.removed, 0)
    // 「所有产物」只保留真正的成果：模型为了完成任务写的脚本、探针文件都算过程产物。
    // 同样依赖 hasDeliverable —— 如果本轮成果就是代码，脚本照样列出。
    message.allArtifacts = dedupeArtifacts(
      taskChanges
        .filter((change) => !isNoisePath(change.path))
        .filter((change) => !isScratchFile(change.path, hasDeliverable)),
    )
  }
}

/** 成品导出后，关闭之前可能因时序提前打开的过程脚本标签。 */
function hideProcessScriptTabs() {
  const hasDeliverable = changes.value.some((change) => isArtifactPath(change.path))
  if (!hasDeliverable) return

  const processPaths = new Set(
    changes.value
      .filter(
        (change) =>
          !isArtifactPath(change.path) &&
          isScratchFile(change.path, true),
      )
      .map((change) => change.path),
  )
  if (!processPaths.size) return

  const activePath = panelTabs.value[activeTabIndex.value]?.path
  const keptTabs = panelTabs.value.filter((tab) => !processPaths.has(tab.path))
  if (keptTabs.length === panelTabs.value.length) return

  for (const tab of panelTabs.value) {
    if (processPaths.has(tab.path)) revokeTab(tab)
  }
  panelTabs.value = keptTabs
  if (!keptTabs.length) {
    activeTabIndex.value = 0
  } else if (activePath && processPaths.has(activePath)) {
    activeTabIndex.value = keptTabs.length - 1
  } else {
    activeTabIndex.value = Math.min(activeTabIndex.value, keptTabs.length - 1)
  }
}

function nextUserTimestamp(list: ChatMessage[], currentIndex: number) {
  for (let i = currentIndex + 1; i < list.length; i += 1) {
    if (list[i].role !== 'user') continue
    const timestamp = list[i].timestamp
    if (timestamp) return timestamp
  }
  return undefined
}

function openFirstEdit(message: ChatMessage) {
  const first = message.editedFiles?.[0]
  if (first) openReviewFor(first)
}

function fileName(path: string) {
  return path.split(/[\\/]/).pop() ?? path
}

function artifactType(path: string) {
  const ext = extensionOf(path)
  const labels: Record<string, string> = {
    pptx: 'PowerPoint',
    ppt: 'PowerPoint',
    docx: 'Word',
    doc: 'Word',
    xlsx: 'Excel',
    xls: 'Excel',
    pdf: 'PDF',
    png: 'PNG 图片',
    jpg: 'JPEG 图片',
    jpeg: 'JPEG 图片',
    gif: 'GIF 图片',
    svg: 'SVG 图片',
    mp4: '视频',
    mp3: '音频',
    zip: '压缩包',
    html: '网页',
    htm: '网页',
    md: 'Markdown',
    csv: 'CSV 数据',
  }
  return labels[ext] ?? '文件'
}

function displayPath(path: string) {
  const normalized = path.replace(/\\/g, '/')
  const workspace = sessionWorkspace.value.replace(/\\/g, '/').replace(/\/+$/, '')
  if (workspace && normalized.toLowerCase().startsWith(workspace.toLowerCase() + '/')) {
    return normalized.slice(workspace.length + 1)
  }
  return normalized
}

/** 紧凑计时：13s / 1m 5s / 1h 2m，用于「已处理」「已完成」。 */
function formatElapsed(ms: number) {
  const totalSeconds = Math.max(0, Math.floor(ms / 1000))
  const hours = Math.floor(totalSeconds / 3600)
  const minutes = Math.floor((totalSeconds % 3600) / 60)
  const seconds = totalSeconds % 60
  if (hours > 0) return `${hours}h ${minutes}m`
  if (minutes > 0) return `${minutes}m ${seconds}s`
  return `${seconds}s`
}

/** 是否有可折叠的过程内容（思考、模型调用、工具结果）。 */
function hasProcess(message: ChatMessage) {
  return !!message.timeline?.length
}

/** 模型输出中是否包含 iframe 级产物；用于让气泡稳定占满可用宽度。 */
function hasRichBlock(content: string) {
  return /(^|\n)```(?:svg|html|widget|interactive|3d)\b/i.test(content || '')
}

function toggleThinking(message: ChatMessage) {
  message.thinkingExpanded = !message.thinkingExpanded
}

async function copyText(text: string) {
  if (navigator.clipboard?.writeText) {
    await navigator.clipboard.writeText(text)
    return
  }
  const textarea = document.createElement('textarea')
  textarea.value = text
  textarea.style.position = 'fixed'
  textarea.style.opacity = '0'
  document.body.appendChild(textarea)
  textarea.select()
  document.execCommand('copy')
  textarea.remove()
}

async function copyMessage(message: ChatMessage) {
  if (!message.content.trim()) {
    ElMessage.warning('这条回答没有可复制的内容')
    return
  }
  try {
    await copyText(message.content)
    ElMessage.success('回答已复制')
  } catch {
    ElMessage.error('复制失败，请手动选择文本')
  }
}

function setMessageFeedback(message: ChatMessage, feedback: 'up' | 'down') {
  message.feedback = message.feedback === feedback ? undefined : feedback
  if (!message.feedback) return
  ElMessage.success(feedback === 'up' ? '感谢反馈' : '已记录反馈，我们会继续改进')
}

function toggleSpeakMessageWithBrowser(index: number, text: string) {
  if (!('speechSynthesis' in window)) {
    ElMessage.warning('当前浏览器不支持语音朗读')
    return
  }
  const playbackSession = speechPlaybackSession
  window.speechSynthesis.cancel()
  const utterance = new SpeechSynthesisUtterance(text)
  utterance.lang = 'zh-CN'
  utterance.rate = 1
  utterance.onstart = () => {
    if (speechPlaybackSession !== playbackSession) return
    setCompanionSpeaking(true)
  }
  utterance.onend = () => {
    if (speechPlaybackSession !== playbackSession) return
    speakingMessageIndex.value = null
    setCompanionSpeaking(false)
  }
  utterance.onerror = () => {
    if (speechPlaybackSession !== playbackSession) return
    speakingMessageIndex.value = null
    setCompanionSpeaking(false)
  }
  speakingMessageIndex.value = index
  setCompanionSpeaking(true)
  window.speechSynthesis.speak(utterance)
}

async function toggleSpeakMessage(message: ChatMessage, index: number) {
  const wasSpeakingThisMessage = speakingMessageIndex.value === index
  speechPlaybackSession += 1
  window.speechSynthesis?.cancel()
  if (wasSpeakingThisMessage) {
    speakingMessageIndex.value = null
    setCompanionSpeaking(false)
    if (digitalHumanEnabled) await digitalHumanRef.value?.stop()
    return
  }

  const text = speechText(message.content)
  if (!text) {
    ElMessage.warning('这条回答没有可朗读的内容')
    return
  }

  if (digitalHumanEnabled) {
    digitalHumanOpen.value = true
    await nextTick()
    speakingMessageIndex.value = index
    setCompanionSpeaking(true)
    try {
      await digitalHumanRef.value?.speak(text)
      return
    } catch {
      speakingMessageIndex.value = null
      setCompanionSpeaking(false)
      ElMessage.warning('本地数字人暂不可用，已切换浏览器朗读')
    }
  }

  speakingMessageIndex.value = null
  setCompanionSpeaking(false)
  toggleSpeakMessageWithBrowser(index, text)
}

function toggleDigitalHuman() {
  if (!digitalHumanEnabled) return
  if (digitalHumanOpen.value) {
    void digitalHumanRef.value?.stop()
    digitalHumanOpen.value = false
    speakingMessageIndex.value = null
    setCompanionSpeaking(false)
  } else {
    digitalHumanOpen.value = true
  }
}

function closeDigitalHuman() {
  void digitalHumanRef.value?.stop()
  digitalHumanOpen.value = false
  speakingMessageIndex.value = null
  setCompanionSpeaking(false)
}

function onDigitalHumanSpeaking(speaking: boolean) {
  if (speaking) return
  speakingMessageIndex.value = null
  setCompanionSpeaking(false)
}

function speechText(markdown: string) {
  return markdown
    .replace(/```[\s\S]*?```/g, ' 代码片段 ')
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
    .replace(/[#>*_`~|]/g, ' ')
    .replace(/\s+/g, ' ')
    .trim()
}

async function regenerateMessage(index: number) {
  if (streaming.value) return
  let previousUser: ChatMessage | undefined
  for (let i = index - 1; i >= 0; i -= 1) {
    if (messages.value[i].role === 'user') {
      previousUser = messages.value[i]
      break
    }
  }
  if (!previousUser?.content.trim()) {
    ElMessage.warning('找不到这条回答对应的用户问题')
    return
  }
  messages.value.splice(index, 1)
  await run(
    previousUser.content,
    undefined,
    newRequestId(),
    previousUser.content,
    [],
  )
}

function formatMessageTime(timestamp: number) {
  const date = new Date(timestamp)
  if (Number.isNaN(date.getTime())) return ''
  const now = new Date()
  const time = `${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
  if (sameDate(date, now)) return `今天 ${time}`
  const yesterday = new Date(now)
  yesterday.setDate(now.getDate() - 1)
  if (sameDate(date, yesterday)) return `昨天 ${time}`
  if (date.getFullYear() === now.getFullYear()) {
    return `${date.getMonth() + 1}/${date.getDate()} ${time}`
  }
  return `${date.getFullYear()}/${date.getMonth() + 1}/${date.getDate()} ${time}`
}

function sameDate(left: Date, right: Date) {
  return (
    left.getFullYear() === right.getFullYear() &&
    left.getMonth() === right.getMonth() &&
    left.getDate() === right.getDate()
  )
}

async function onArtifactDownload(artifact: FileChange) {
  if (!artifact.artifactId) {
    ElMessage.warning('该文件缺少对象存储 ID，无法下载')
    return
  }
  try {
    await downloadArtifact(sessionId.value, artifact.artifactId, fileName(artifact.path))
    ElMessage.success('已开始下载')
  } catch (error) {
    console.error('artifact download failed', artifact.path, error)
  }
}

/** 把当前聊天产物复制到个人文档库，后续编辑不会改动原聊天产物。 */
const savingArtifactPath = ref('')
async function onSaveToMyDocuments(artifact: FileChange) {
  if (!auth.hasPermi('my:document:list') || !auth.hasPermi('chat:file:read')) {
    ElMessage.warning('当前账号没有保存文档权限')
    return
  }
  if (!artifact.artifactId) {
    ElMessage.warning('该文件缺少对象存储 ID，无法保存')
    return
  }
  if (savingArtifactPath.value) return
  savingArtifactPath.value = artifact.path
  try {
    await saveArtifactToMyDocuments(sessionId.value, artifact.artifactId)
    ElMessage.success('已保存至我的文档，可在左侧“我的文档”中查看和编辑')
  } catch (error) {
    console.error('save artifact to my documents failed', artifact.path, error)
  } finally {
    savingArtifactPath.value = ''
  }
}

async function downloadActiveArtifact() {
  const tab = activeTab.value
  if (!tab?.artifactId) {
    ElMessage.warning('该文件没有可下载的产物对象')
    return
  }
  await downloadArtifact(sessionId.value, tab.artifactId, fileName(tab.path))
}

/* ---------- 右侧预览 ---------- */
const panelMode = ref<'files' | 'artifacts'>('files')
const panelTitle = computed(() => (panelMode.value === 'artifacts' ? '产物' : '文件'))
/** 「查看所有产物」列表打开时展示的文件集合。 */
const panelArtifacts = ref<FileChange[]>([])

/** 在右侧面板里列出某条消息的全部产物。 */
function openArtifacts(message: ChatMessage) {
  panelArtifacts.value = message.allArtifacts ?? []
  panelMode.value = 'artifacts'
  reviewVisible.value = true
}

/** 产物列表里点击一项：有 diff 的进审查，否则按文件类型预览（脚本按文本展示）。 */
function openArtifactItem(change: FileChange) {
  if (change.diff && (change.added > 0 || change.removed > 0)) {
    openReviewFor(change)
    return
  }
  openArtifactDefault(change)
}
/**
 * 面板里一个打开中的文件。
 *
 * <p>有两种形态：{@code diff} 展示代码改动，{@code preview} 展示文件内容。
 * 每个标签各自持有预览资源（blob URL 必须独立，否则切换标签会互相释放）。</p>
 */
interface PanelTab {
  path: string
  /** MinIO 产物 ID；diff 标签为空。 */
  artifactId?: string
  mode: 'diff' | 'preview'
  /** diff 标签对应的改动序号。 */
  seq?: number
  kind: 'frame' | 'srcdoc' | 'image' | 'video' | 'markdown' | 'text' | 'office' | 'collabora' | 'none'
  loading: boolean
  url: string
  html: string
  text: string
  /** 该标签创建的 blob URL，关闭时需要释放。 */
  objectUrl: string
  /** Collabora iframe 的 name，用于提交隐藏表单。 */
  collaboraFrameName?: string
  collaboraFormSubmitted?: boolean
}

const panelTabs = ref<PanelTab[]>([])
const activeTabIndex = ref(0)
const activeTab = computed<PanelTab | undefined>(() => panelTabs.value[activeTabIndex.value])
const isPanelEmpty = computed(() => panelMode.value === 'files' && !activeTab.value)
const collaboraEnabled = ref(false)
const collaboraEditableExtensions = ref<Set<string>>(new Set())
let collaboraFrameSequence = 0

/** 当前标签对应的改动（用于渲染 diff，随 changes 更新自动跟随）。 */
const activeDiff = computed(() => {
  const tab = activeTab.value
  if (!tab || tab.mode !== 'diff') return undefined
  return changes.value.find((c) => c.seq === tab.seq)
})

/** 标签栏里每个标签的路径集合，便于去重。 */
function findTab(path: string, mode: 'diff' | 'preview', artifactId?: string) {
  return panelTabs.value.findIndex(
    (tab) =>
      tab.path === path &&
      tab.mode === mode &&
      (mode === 'diff' || tab.artifactId === artifactId),
  )
}

function revokeTab(tab: PanelTab) {
  if (tab.objectUrl) {
    URL.revokeObjectURL(tab.objectUrl)
    tab.objectUrl = ''
  }
}

function previewKindOf(path: string) {
  const ext = extensionOf(path)
  if (ext === 'pdf') return 'frame' as const
  if (['pptx', 'ppt', 'docx', 'doc', 'xlsx', 'xls', 'odt', 'odp', 'ods', 'rtf'].includes(ext)) {
    return 'office' as const
  }
  if (ext === 'html' || ext === 'htm') return 'srcdoc' as const
  if (ext === 'md' || ext === 'markdown') return 'markdown' as const
  if (['png', 'jpg', 'jpeg', 'gif', 'svg', 'webp', 'bmp', 'ico'].includes(ext)) return 'image' as const
  if (['mp4', 'm4v', 'webm', 'mov', 'ogv', 'ogg'].includes(ext)) return 'video' as const
  if (
    [
      'txt', 'csv', 'json', 'log', 'xml', 'yml', 'yaml', 'ini',
      'css', 'js', 'ts', 'java', 'py', 'sql', 'sh',
    ].includes(ext)
  ) {
    return 'text' as const
  }
  return 'none' as const
}

async function loadCollaboraConfig() {
  try {
    const config = await getCollaboraConfig()
    collaboraEnabled.value = config.enabled
    collaboraEditableExtensions.value = new Set(config.editableExtensions || [])
  } catch {
    collaboraEnabled.value = false
    collaboraEditableExtensions.value = new Set()
  }
}

function canOnlineEdit(artifact: FileChange) {
  return (
    collaboraEnabled.value &&
    Boolean(artifact.artifactId) &&
    collaboraEditableExtensions.value.has(extensionOf(artifact.path))
  )
}

async function openArtifactDefault(artifact: FileChange) {
  if (canOnlineEdit(artifact)) {
    await editArtifact(artifact)
    return
  }
  await previewArtifact(artifact)
}

function submitCollaboraLaunch(tab: PanelTab, launch: CollaboraLaunch) {
  if (!tab.collaboraFrameName) return
  const form = document.createElement('form')
  form.method = 'POST'
  // 当前 Collabora 从 cool.html 的查询参数读取 WOPISrc；access_token 仍只走 POST 正文。
  const action = new URL(launch.actionUrl, window.location.origin)
  action.searchParams.set('WOPISrc', launch.wopiSrc)
  form.action = action.toString()
  form.target = tab.collaboraFrameName
  form.style.display = 'none'
  const fields: Record<string, string> = {
    access_token: launch.accessToken,
    access_token_ttl: String(launch.accessTokenTtl),
    WOPISrc: launch.wopiSrc,
    ui: launch.ui || '{}',
  }
  for (const [name, value] of Object.entries(fields)) {
    const input = document.createElement('input')
    input.type = 'hidden'
    input.name = name
    input.value = value
    form.appendChild(input)
  }
  document.body.appendChild(form)
  tab.collaboraFormSubmitted = true
  form.submit()
  form.remove()
}

/** 在右侧标签内启动真实可编辑、可回写的 LibreOffice Online 会话。 */
async function editArtifact(artifact: FileChange) {
  if (!canOnlineEdit(artifact) || !artifact.artifactId) {
    await previewArtifact(artifact)
    return
  }
  panelMode.value = 'files'
  reviewVisible.value = true
  const existingEditor = panelTabs.value.findIndex(
    (tab) =>
      tab.mode === 'preview' &&
      tab.artifactId === artifact.artifactId &&
      tab.kind === 'collabora',
  )
  if (existingEditor >= 0) {
    activeTabIndex.value = existingEditor
    return
  }
  for (let index = panelTabs.value.length - 1; index >= 0; index -= 1) {
    const tab = panelTabs.value[index]
    if (tab.mode === 'preview' && tab.artifactId === artifact.artifactId) {
      closePanelTab(index)
    }
  }
  panelTabs.value.push({
    path: artifact.path,
    artifactId: artifact.artifactId,
    mode: 'preview',
    kind: 'collabora',
    loading: true,
    url: '',
    html: '',
    text: '',
    objectUrl: '',
  })
  const tab = panelTabs.value[panelTabs.value.length - 1]
  activeTabIndex.value = panelTabs.value.length - 1
  try {
    const launch = await openCollaboraSession(artifact.artifactId, sessionId.value)
    if (!launch.enabled) throw new Error('在线 Office 编辑未启用')
    tab.collaboraFrameName = `collabora-editor-${++collaboraFrameSequence}`
    await nextTick()
    submitCollaboraLaunch(tab, launch)
  } catch (error) {
    tab.kind = 'none'
    tab.loading = false
    ElMessage.error(extractErrorMessage(error))
  }
}

function onCollaboraFrameLoad(tab: PanelTab) {
  if (tab.kind === 'collabora' && tab.collaboraFormSubmitted) tab.loading = false
}

/** 下载文件并生成该标签专属的 blob URL。 */
async function fetchArtifactBlobUrl(
  tab: PanelTab,
  artifact: FileChange,
  preview: boolean,
  mimeType?: string,
) {
  if (!artifact.artifactId) throw new Error('缺少产物 ID')
  const url = preview
    ? artifactPreviewPath(sessionId.value, artifact.artifactId)
    : artifactContentPath(sessionId.value, artifact.artifactId)
  const blob = await request.get<Blob>(url, {
    responseType: 'blob',
    timeout: 180000,
  })
  revokeTab(tab)
  tab.objectUrl = URL.createObjectURL(
    mimeType ? new Blob([blob], { type: mimeType }) : blob,
  )
  return tab.objectUrl
}

/** 关闭单个标签；关的是当前标签时切到相邻的一个。 */
function closePanelTab(index: number) {
  const tab = panelTabs.value[index]
  if (!tab) return
  revokeTab(tab)
  panelTabs.value.splice(index, 1)
  if (!panelTabs.value.length) {
    activeTabIndex.value = 0
    return
  }
  if (activeTabIndex.value >= panelTabs.value.length) {
    activeTabIndex.value = panelTabs.value.length - 1
  } else if (index < activeTabIndex.value) {
    activeTabIndex.value -= 1
  }
}

/** 关闭全部标签并释放资源。 */
function closeAllPanelTabs() {
  for (const tab of panelTabs.value) revokeTab(tab)
  panelTabs.value = []
  activeTabIndex.value = 0
}

/**
 * 在右侧面板打开文件预览（PDF / Word / Excel / PPT / HTML / MD 等优先走这里）。
 *
 * <p>同一个文件已打开时直接切到那个标签，不重复加载；否则新建标签。
 * 多个文件可以同时开着，像编辑器那样切换。</p>
 */
async function previewArtifact(artifact: FileChange, force = false) {
  panelMode.value = 'files'
  reviewVisible.value = true

  const existing = findTab(artifact.path, 'preview', artifact.artifactId)
  if (existing >= 0) {
    const isActiveEditor = panelTabs.value[existing]?.kind === 'collabora'
    if (!force || !isActiveEditor) {
      activeTabIndex.value = existing
      return
    }
    // 显式切换为只读快速预览时，先关闭该文件正在编辑的 Collabora iframe。
    closePanelTab(existing)
  }

  const kind = previewKindOf(artifact.path)
  panelTabs.value.push({
    path: artifact.path,
    artifactId: artifact.artifactId,
    mode: 'preview',
    kind,
    loading: false,
    url: '',
    html: '',
    text: '',
    objectUrl: '',
  })
  // 必须通过数组中的响应式代理更新，直接修改 push 前的原始对象不会触发视图刷新。
  const tab = panelTabs.value[panelTabs.value.length - 1]
  activeTabIndex.value = panelTabs.value.length - 1
  if (kind === 'none' || !artifact.artifactId) return

  tab.loading = true
  try {
    let loaded = false
    let lastError: unknown
    for (let attempt = 0; attempt < 2; attempt += 1) {
      try {
        if (kind === 'office') {
          tab.url = await fetchArtifactBlobUrl(tab, artifact, true, 'application/pdf')
          tab.kind = 'frame'
        } else if (kind === 'frame') {
          tab.url = await fetchArtifactBlobUrl(tab, artifact, true, 'application/pdf')
        } else if (kind === 'image') {
          tab.url = await fetchArtifactBlobUrl(tab, artifact, false)
        } else if (kind === 'video') {
          tab.url = await fetchArtifactBlobUrl(
            tab,
            artifact,
            false,
            videoMimeType(artifact.path),
          )
        } else if (kind === 'srcdoc') {
          tab.html = await request.get<string>(
            artifactContentPath(sessionId.value, artifact.artifactId),
            {
              responseType: 'text',
            },
          )
        } else if (kind === 'markdown') {
          const text = await request.get<string>(
            artifactContentPath(sessionId.value, artifact.artifactId),
            { responseType: 'text' },
          )
          tab.html = renderMarkdown(text)
        } else if (kind === 'text') {
          tab.text = await request.get<string>(
            artifactContentPath(sessionId.value, artifact.artifactId),
            { responseType: 'text' },
          )
        }
        loaded = true
        break
      } catch (error) {
        lastError = error
        if (attempt === 0) {
          await new Promise((resolve) => window.setTimeout(resolve, 700))
        }
      }
    }
    if (!loaded) throw lastError ?? new Error('预览加载失败')
  } catch {
    tab.kind = 'none'
  } finally {
    tab.loading = false
  }
}

function videoMimeType(path: string) {
  const ext = extensionOf(path)
  if (ext === 'webm') return 'video/webm'
  if (ext === 'mov') return 'video/quicktime'
  if (ext === 'ogv' || ext === 'ogg') return 'video/ogg'
  return 'video/mp4'
}

watch(reviewVisible, (visible) => {
  if (!visible) closeAllPanelTabs()
})

/** 右侧面板元素，用于进入全屏。 */
const panelRef = ref<HTMLElement | null>(null)
/** 面板当前是否处于全屏。 */
const panelFullscreen = ref(false)

/** 同步全屏状态；面板被关闭或按 Esc 退出时也要跟着更新图标。 */
function onFullscreenChange() {
  panelFullscreen.value = !!panelRef.value && document.fullscreenElement === panelRef.value
  syncSandboxFullscreen()
}

/** 进入或退出面板全屏。 */
function toggleFullscreen() {
  const el = panelRef.value
  if (!el) return
  if (document.fullscreenElement) {
    document.exitFullscreen().catch(() => {})
    return
  }
  if (!el.requestFullscreen) {
    ElMessage.warning('当前浏览器不支持全屏')
    return
  }
  el.requestFullscreen().catch(() => {
    ElMessage.warning('无法进入全屏')
  })
}

function openReviewFor(change: FileChange) {
  panelMode.value = 'files'
  selectedSeq.value = change.seq
  reviewVisible.value = true

  const existing = findTab(change.path, 'diff')
  if (existing >= 0) {
    // 同一文件的改动已在标签里：切过去并更新序号（diff 内容会跟着刷新）。
    panelTabs.value[existing].seq = change.seq
    activeTabIndex.value = existing
    return
  }
  panelTabs.value.push({
    path: change.path,
    mode: 'diff',
    seq: change.seq,
    kind: 'none',
    loading: false,
    url: '',
    html: '',
    text: '',
    objectUrl: '',
  })
  activeTabIndex.value = panelTabs.value.length - 1
}

const diffLines = computed(() => {
  const text = activeDiff.value?.diff ?? ''
  return text.length ? text.replace(/\n$/, '').split('\n') : []
})

function lineClass(line: string) {
  if (line.startsWith('+')) return 'diff-add'
  if (line.startsWith('-')) return 'diff-del'
  return 'diff-ctx'
}

async function loadChanges() {
  if (!sessionId.value) return
  try {
    const list = await listChanges(sessionId.value)
    changes.value = list
    openNewArtifactPreview(list)
    const edits = list.filter((c) => !!c.diff && (c.added > 0 || c.removed > 0))
    if (!edits.some((c) => c.seq === selectedSeq.value)) {
      selectedSeq.value = edits.length ? edits[edits.length - 1].seq : 0
    }
  } catch {
    // 忽略，避免打断对话
  }
}

/** 从搜索结果直接打开指定产物。 */
async function openRequestedPreview() {
  const path = route.query.previewPath
  if (typeof path !== 'string' || !path) return
  const artifact = [...changes.value]
    .reverse()
    .find((change) => change.path === path)
  if (artifact) await previewArtifact(artifact)
}

/** 历史会话恢复时自动打开最近一个已登记产物。 */
async function openLatestArtifactIfNeeded() {
  if (!reviewVisible.value || panelTabs.value.length) return
  const latest = [...changes.value]
    .reverse()
    .find(
      (change) =>
        !!change.artifactId &&
        isArtifactPath(change.path) &&
        !isNoisePath(change.path),
    )
  if (latest) await previewArtifact(latest)
}

/** 本轮新产出的交付文件出现后，自动在右侧打开渲染。 */
function openNewArtifactPreview(list: FileChange[]) {
  if (
    !autoPreviewState.active ||
    autoPreviewState.sessionId !== sessionId.value
  ) {
    return
  }

  const candidates = list
    .filter(
      (change) =>
        change.seq > autoPreviewState.baselineSeq &&
        change.timestamp >= autoPreviewState.startedAt - 1000 &&
        isArtifactPath(change.path) &&
        !autoPreviewState.openedPaths.has(change.path),
    )
    .sort((a, b) => a.seq - b.seq)

  if (!candidates.length) return
  for (const change of candidates) autoPreviewState.openedPaths.add(change.path)
  void previewArtifact(candidates[candidates.length - 1])
}

function beginAutoPreview() {
  window.clearTimeout(autoPreviewStopTimer)
  autoPreviewState.active = true
  autoPreviewState.sessionId = sessionId.value
  autoPreviewState.startedAt = Date.now()
  autoPreviewState.baselineSeq = changes.value.reduce(
    (max, change) => Math.max(max, change.seq),
    0,
  )
  autoPreviewState.openedPaths.clear()
}

function stopAutoPreviewSoon() {
  window.clearTimeout(autoPreviewStopTimer)
  autoPreviewStopTimer = window.setTimeout(() => {
    autoPreviewState.active = false
  }, 6000)
}

async function loadPermissions() {
  permissions.value = await listPermissions()
}

/** 判断异步任务是否仍属于当前激活的会话代次。 */
function isCurrentSession(id: string, revision: number) {
  return activeSessionRevision === revision && sessionId.value === id
}

/** 原子切换会话上下文，先作废旧请求、事件与定时器，避免跨会话写入 Durable ID。 */
function activateSession(id: string) {
  resetChatFollow()
  activeSessionRevision += 1
  interactionSyncRevision += 1
  durableResumeRevision += 1
  interactionSyncInFlight = false
  durableResumeInFlight = false
  controller.value?.abort()
  controller.value = null
  streaming.value = false
  window.clearInterval(streamElapsedTimer)
  streamElapsedTimer = 0
  sessionId.value = id
  durableThreadId.value = 'main'
  durableTurnId.value = ''
  cancelRequested.value = false
  nativeToolBlockers.value = []
  pendingInteractions.value = []
  locallyResolvedInteractions.clear()
  interactionDialogVisible.value = false
  previousPendingInteractionCount = 0
  terminalTurnHandled = ''
  resetAnswerStream()
  resetThinkingStream()
  streamCitations.value = []
  resetProcessTimeline()
  streamSteps.value = []
  toolStatus.value = ''
}

async function loadSessionMeta(id: string) {
  const revision = activeSessionRevision
  try {
    const meta = await getSessionMeta(id)
    if (!isCurrentSession(id, revision)) return
    sessionWorkspace.value = meta.workspace ?? ''
    sessionWorkspaceLabel.value = meta.workspaceName ?? ''
    sessionPermission.value = meta.permission ?? 'BYPASS'
    sessionPlanMode.value = meta.planMode ?? false
    sessionGoal.value = meta.goal ?? ''
    sessionAgentId.value = meta.agentId ?? null
    durableThreadId.value = meta.durableThreadId || 'main'
    if ((meta.durableTurnId || '') !== durableTurnId.value) terminalTurnHandled = ''
    durableTurnId.value = meta.durableTurnId || ''
    if (!durableTurnId.value) cancelRequested.value = false
    void syncPendingInteractions()
  } catch {
    if (!isCurrentSession(id, revision)) return
    sessionWorkspace.value = ''
    sessionWorkspaceLabel.value = ''
    sessionPermission.value = 'BYPASS'
    sessionPlanMode.value = false
    sessionGoal.value = ''
    sessionAgentId.value = null
    durableThreadId.value = 'main'
    durableTurnId.value = ''
    cancelRequested.value = false
  }
}

async function syncPendingInteractions(force = false) {
  const sid = sessionId.value
  const threadId = durableThreadId.value || 'main'
  const turnId = durableTurnId.value
  const sessionRevision = activeSessionRevision
  if (!sid || !turnId) {
    pendingInteractions.value = []
    interactionDialogVisible.value = false
    previousPendingInteractionCount = 0
    return
  }
  if (interactionSyncInFlight && !force) return
  interactionSyncInFlight = true
  const syncRevision = ++interactionSyncRevision
  const stillCurrent = () =>
    syncRevision === interactionSyncRevision &&
    isCurrentSession(sid, sessionRevision) &&
    (durableThreadId.value || 'main') === threadId &&
    durableTurnId.value === turnId
  try {
    const rawItems = await listDurableInteractions(sid, threadId, turnId)
    pruneLocallyResolvedInteractions(turnId, rawItems)
    const items = rawItems.filter(
      (item) => !item.automatic && !isLocallyResolvedInteraction(turnId, item.id),
    )
    if (!stillCurrent()) return
    if (streaming.value || cancelRequested.value) {
      const turn = await getDurableTurn(sid, threadId, turnId)
      if (!stillCurrent()) return
      if (
        turn.status === 'SUCCEEDED' ||
        turn.status === 'FAILED' ||
        turn.status === 'CANCELLED' ||
        turn.status === 'CONVERTED'
      ) {
        await handleTerminalTurn(turn)
        return
      }
    }
    if (cancelRequested.value) {
      try {
        const progress = await getDurableTurnProgressView(
          sid,
          threadId,
          turnId,
        )
        if (!stillCurrent()) return
        nativeToolBlockers.value = (progress.blockers ?? []).filter(
          (item) => item.kind === 'NATIVE_TOOL_RECONCILIATION',
        )
      } catch {
        nativeToolBlockers.value = []
      }
    } else {
      nativeToolBlockers.value = []
    }
    if (!stillCurrent()) return
    const hadPending = previousPendingInteractionCount > 0
    if (!hadPending && items.length) {
      const sessionTitle =
        harness.sessions.find((item) => item.sessionId === sid)?.title ?? '当前对话'
      if (
        notificationSettings.permissionNotifications &&
        items.some((item) => item.kind === 'confirmation') &&
        desktopNotificationsAllowed('unfocused')
      ) {
        notifyDesktop('需要你的批准', `${sessionTitle} 正在等待权限确认`, `permission-${sessionId.value}`)
      } else if (
        notificationSettings.questionNotifications &&
        items.some((item) => item.kind !== 'confirmation') &&
        desktopNotificationsAllowed('unfocused')
      ) {
        notifyDesktop('需要你的回答', `${sessionTitle} 正在等待你补充信息`, `question-${sessionId.value}`)
      }
    }
    pendingInteractions.value = items
    previousPendingInteractionCount = items.length
    for (const item of items) {
      if (!(item.id in interactionTexts.value)) interactionTexts.value[item.id] = ''
      if (!(item.id in interactionErrors.value)) interactionErrors.value[item.id] = false
    }
    interactionDialogVisible.value = items.length > 0
    if (!streaming.value && (items.length > 0 || hadPending)) {
      void resumeDurableTurn()
    }
  } catch (error) {
    if (!stillCurrent()) return
    const status = (error as { response?: { status?: number } })?.response?.status
    if (status === 404) {
      pendingInteractions.value = []
      interactionDialogVisible.value = false
      previousPendingInteractionCount = 0
    }
  } finally {
    if (syncRevision === interactionSyncRevision) interactionSyncInFlight = false
  }
}

function httpStatus(error: unknown) {
  return (error as { response?: { status?: number } } | null)?.response?.status
}

function isLocallyResolvedInteraction(turnId: string, interactionId: string) {
  return locallyResolvedInteractions.get(turnId)?.has(interactionId) ?? false
}

function pruneLocallyResolvedInteractions(turnId: string, serverItems: DurableInteraction[]) {
  const resolved = locallyResolvedInteractions.get(turnId)
  if (!resolved) return
  const serverIds = new Set(serverItems.map((item) => item.id))
  for (const id of [...resolved]) {
    if (!serverIds.has(id)) resolved.delete(id)
  }
  if (!resolved.size) locallyResolvedInteractions.delete(turnId)
}

function settleResolvedInteraction(turnId: string, interactionId: string) {
  let resolved = locallyResolvedInteractions.get(turnId)
  if (!resolved) {
    resolved = new Set<string>()
    locallyResolvedInteractions.set(turnId, resolved)
  }
  resolved.add(interactionId)
  pendingInteractions.value = pendingInteractions.value.filter((item) => item.id !== interactionId)
  delete interactionTexts.value[interactionId]
  delete interactionErrors.value[interactionId]
  previousPendingInteractionCount = pendingInteractions.value.length
  interactionDialogVisible.value = pendingInteractions.value.length > 0
}

/** SSE 可能因网络重置丢失终态事件；轮询兜底保证页面不会永久停在“正在思考”。 */
async function handleTerminalTurn(
  turn: Awaited<ReturnType<typeof getDurableTurn>>,
) {
  if (terminalTurnHandled === turn.turnId) return
  terminalTurnHandled = turn.turnId
  cancelRequested.value = false
  nativeToolBlockers.value = []
  pendingInteractions.value = []
  interactionDialogVisible.value = false
  previousPendingInteractionCount = 0

  if (streaming.value) {
    controller.value?.abort()
    controller.value = null
    streaming.value = false
    window.clearInterval(streamElapsedTimer)
    resetAnswerStream()
    resetThinkingStream()
    streamSteps.value = []
    toolStatus.value = ''
    await loadHistory(sessionId.value)
    await loadChanges()
    await openLatestArtifactIfNeeded()
    refreshSessionList()
  }

  await appendTerminalFailure(turn)
  scheduleTerminalHistoryRefresh(turn)
}

async function appendTerminalFailure(
  turn: Awaited<ReturnType<typeof getDurableTurn>>,
) {
  if (turn.status !== 'FAILED' || !turn.error) return
  const content = `执行失败：${shorten(turn.error, 500)}`
  const alreadyShown = messages.value.some(
    (message) => message.role === 'assistant' && message.content.startsWith('执行失败：'),
  )
  if (!alreadyShown) {
    messages.value.push({
      role: 'assistant',
      content,
      timestamp: Date.now(),
    })
  }
  ElMessage.error('任务执行失败：模型流连接已重置')
  await scrollToBottom()
}

function scheduleTerminalHistoryRefresh(
  turn: Awaited<ReturnType<typeof getDurableTurn>>,
) {
  const currentSessionId = sessionId.value
  for (const timer of terminalRefreshTimers) window.clearTimeout(timer)
  terminalRefreshTimers = []
  for (const delay of [900, 2600]) {
    terminalRefreshTimers.push(
      window.setTimeout(async () => {
        if (!sessionId.value || sessionId.value !== currentSessionId) return
        await loadHistory(sessionId.value)
        await loadChanges()
        await openLatestArtifactIfNeeded()
        if (turn.status === 'FAILED') await appendTerminalFailure(turn)
        assignResultCards()
        await scrollToBottom()
      }, delay),
    )
  }
}

/**
 * 页面刷新或另一实例处理完交互后，重新接上原 Turn 的事件流。
 *
 * <p>只观察原 Turn，不提交新任务。等待中的 Turn 会保持连接，审批、人工结果或
 * Signal 到达后继续显示模型后续输出，并把 committed 消息写入轨迹。</p>
 */
async function resumeDurableTurn() {
  if (
    durableResumeInFlight ||
    streaming.value ||
    !sessionId.value ||
    !durableTurnId.value
  ) {
    return
  }
  const sid = sessionId.value
  const turnId = durableTurnId.value
  const threadId = durableThreadId.value || 'main'
  const sessionRevision = activeSessionRevision
  const resumeRevision = ++durableResumeRevision
  durableResumeInFlight = true
  const stillCurrent = () =>
    resumeRevision === durableResumeRevision &&
    isCurrentSession(sid, sessionRevision) &&
    (durableThreadId.value || 'main') === threadId &&
    durableTurnId.value === turnId
  try {
    const turn = await getDurableTurn(sid, threadId, turnId)
    if (!stillCurrent()) return
    if (
      turn.status === 'SUCCEEDED' ||
      turn.status === 'FAILED' ||
      turn.status === 'CANCELLED' ||
      turn.status === 'CONVERTED'
    ) {
      await handleTerminalTurn(turn)
      return
    }
    cancelRequested.value =
      turn.status === 'CANCELLING' || turn.cancellationRequested === true
    const startedAt = Date.now()
    let finalized = false
    let errorMessage = ''
    streaming.value = true
    resetAnswerStream()
    resetThinkingStream()
    streamCitations.value = []
    resetProcessTimeline()
    streamSteps.value = []
    toolStatus.value = '继续观察任务'
    streamElapsedMs.value = 0
    window.clearInterval(streamElapsedTimer)
    streamElapsedTimer = window.setInterval(() => {
      streamElapsedMs.value = Date.now() - startedAt
    }, 1000)
    const ctrl = new AbortController()
    controller.value = ctrl
    const eventIds = new Set<string>()
    const streamContext = { sessionId: sid, revision: sessionRevision, threadId, turnId }
    const finish = () => {
      if (finalized) return
      finalized = true
      if (!isStreamContextCurrent(streamContext)) return
      finalize(Date.now() - startedAt)
      streaming.value = false
    }
    try {
      await followDurableTurn({
        sessionId: sid,
        threadId,
        turnId,
        seenEventIds: eventIds,
        signal: ctrl.signal,
        handlers: {
          onEvent(event, data) {
            handleStreamEvent(event, data, streamContext)
          },
          onThinkingStart() {
            if (!stillCurrent()) return
            finishActiveThinking()
            resetThinkingStream()
            scrollToBottom()
          },
          onThinkingDelta(delta) {
            if (!stillCurrent()) return
            appendThinkingDelta(delta)
          },
          onThinkingEnd() {
            if (!stillCurrent()) return
            finishActiveThinking()
            scrollToBottom()
          },
          onDelta(delta) {
            if (!stillCurrent()) return
            appendAnswerDelta(delta)
            scrollToBottom()
          },
          onToolCall(name) {
            if (!stillCurrent()) return
            toolStatus.value = name
            scrollToBottom()
          },
          onToolEnd() {
            if (!stillCurrent()) return
            toolStatus.value = ''
          },
          onConfirm() {
            ElMessage.warning('该操作需要人工确认')
          },
          onMessageCompleted(data) {
            handleStreamEvent('durableEvent', data, streamContext)
          },
          onCursor(value) {
            if (value) {
              durableCursors.set(sid, value)
              localStorage.setItem(`harness-durable-cursor:${sid}`, value)
            }
          },
          onDone() {
            finish()
          },
          onError(err) {
            errorMessage = err instanceof Error ? err.message : String(err)
          },
        },
      })
      if (
        errorMessage &&
        !streamText.value.trim() &&
        !streamThinking.value.trim() &&
        !hasThinkingTimelineEntry()
      ) {
        messages.value.push({
          role: 'assistant',
          content: `执行失败：${shorten(errorMessage, 500)}`,
          timestamp: Date.now(),
          durationMs: Date.now() - startedAt,
        })
      }
      finish()
    } finally {
      if (isStreamContextCurrent(streamContext)) {
        window.clearInterval(streamElapsedTimer)
        streaming.value = false
        resetAnswerStream()
        resetThinkingStream()
        streamCitations.value = []
        resetProcessTimeline()
        streamSteps.value = []
        toolStatus.value = ''
        refreshChangesSoon()
      }
      if (controller.value === ctrl) controller.value = null
    }
  } catch {
    // Turn 已被清理或暂时不可达；交互轮询会在下一轮重试。
  } finally {
    if (resumeRevision === durableResumeRevision) durableResumeInFlight = false
  }
}

async function respondApproval(item: DurableInteraction, approved: boolean) {
  if (interactionSubmitting.value || !pendingInteractions.value.some((value) => value.id === item.id)) {
    return
  }
  const turnId = durableTurnId.value
  const fingerprint = `respond|${turnId}|${item.id}|${approved}`
  const requestId = beginDurableAction(sessionId.value, 'approve', fingerprint)
  interactionSubmitting.value = item.id
  try {
    await retryChatAction(() =>
      controlDurableTurn(
        sessionId.value,
        durableThreadId.value || 'main',
        turnId,
        'respond',
        { interactionId: item.id, approved },
        requestId,
        true,
      ),
    )
    completeDurableAction(sessionId.value, 'approve', fingerprint, requestId)
    settleResolvedInteraction(turnId, item.id)
    ElMessage.success(approved ? '已同意' : '已拒绝')
    void syncPendingInteractions(true)
    if (!streaming.value) void resumeDurableTurn()
  } catch (error) {
    if (httpStatus(error) === 409) {
      completeDurableAction(sessionId.value, 'approve', fingerprint, requestId)
      settleResolvedInteraction(turnId, item.id)
      void syncPendingInteractions(true)
      if (!streaming.value) void resumeDurableTurn()
      ElMessage.info('该审批已处理，已自动刷新状态')
    } else {
      ElMessage.error(extractErrorMessage(error))
    }
  } finally {
    interactionSubmitting.value = ''
  }
}

async function respondToolResult(item: DurableInteraction) {
  if (interactionSubmitting.value || !pendingInteractions.value.some((value) => value.id === item.id)) {
    return
  }
  const text = (interactionTexts.value[item.id] || '').trim()
  const error = Boolean(interactionErrors.value[item.id])
  const turnId = durableTurnId.value
  const fingerprint = `tool|${turnId}|${item.id}|${error}|${text}`
  const requestId = beginDurableAction(sessionId.value, 'tool', fingerprint)
  interactionSubmitting.value = item.id
  try {
    await retryChatAction(() =>
      respondDurableTool(
        sessionId.value,
        durableThreadId.value || 'main',
        turnId,
        item.id,
        requestId,
        error,
        text,
        true,
      ),
    )
    completeDurableAction(sessionId.value, 'tool', fingerprint, requestId)
    settleResolvedInteraction(turnId, item.id)
    ElMessage.success('工具结果已提交')
    void syncPendingInteractions(true)
    if (!streaming.value) void resumeDurableTurn()
  } catch (errorValue) {
    if (httpStatus(errorValue) === 409) {
      completeDurableAction(sessionId.value, 'tool', fingerprint, requestId)
      settleResolvedInteraction(turnId, item.id)
      void syncPendingInteractions(true)
      if (!streaming.value) void resumeDurableTurn()
      ElMessage.info('该交互已处理，已自动刷新状态')
    } else {
      ElMessage.error(extractErrorMessage(errorValue))
    }
  } finally {
    interactionSubmitting.value = ''
  }
}

function compactInteractionCall(value: unknown) {
  if (value == null) return '无附加参数'
  try {
    return JSON.stringify(value, null, 2)
  } catch {
    return String(value)
  }
}

async function onPermissionChange(value: string) {
  if (!sessionId.value) return
  try {
    await updatePermission(sessionId.value, value)
    ElMessage.success('访问权限已更新')
  } catch {
    // 拦截器已提示
  }
}

function onPlusCommand(command: string) {
  if (command === 'upload') {
    openAttachmentPicker()
  } else if (command === 'files') {
    insertMentionTrigger()
  } else if (command === 'goal') {
    openGoalDialog()
  } else if (command === 'plan') {
    togglePlanMode()
  } else if (command === 'draw') {
    drawVisible.value = true
  }
}

function onDrawInsert(dataUrl: string) {
  pendingImage.value = dataUrl
}

const MAX_ATTACHMENTS = 8
const MAX_ATTACHMENT_BYTES = 50 * 1024 * 1024
const MAX_INLINE_IMAGE_BYTES = 20 * 1024 * 1024
const MAX_TOTAL_INLINE_IMAGE_BYTES = 24 * 1024 * 1024
const pendingAttachmentKeys = computed(() =>
  pendingAttachments.value.map((item) => `${item.file.name}|${item.file.size}`),
)
const remainingAttachmentSlots = computed(() =>
  Math.max(0, MAX_ATTACHMENTS - pendingAttachments.value.length),
)
const INLINE_IMAGE_TYPES = new Set([
  'image/png',
  'image/jpeg',
  'image/jpg',
  'image/webp',
  'image/gif',
])

function openAttachmentPicker() {
  if (!canUploadLocalFile.value) {
    ElMessage.warning('当前账号没有上传附件权限')
    return
  }
  attachmentInput.value?.click()
}

function closeComposerPlusMenu() {
  attachPopoverVisible.value = false
  plusDropdownRef.value?.handleClose?.()
}

function chooseLocalFile() {
  closeComposerPlusMenu()
  openAttachmentPicker()
}

function openMyDocumentPicker() {
  if (!canUseMyDocuments.value) {
    ElMessage.warning('需要我的文档列表、打开和附件上传权限')
    return
  }
  closeComposerPlusMenu()
  myDocumentPickerVisible.value = true
}

async function addMyDocumentsToChat(documents: MyDocument[]) {
  if (!documents.length || importingMyDocuments.value) return
  importingMyDocuments.value = true
  const beforeCount = pendingAttachments.value.length
  try {
    for (const document of documents) {
      if (pendingAttachments.value.length >= MAX_ATTACHMENTS) {
        ElMessage.warning(`一次最多上传 ${MAX_ATTACHMENTS} 个附件`)
        break
      }
      try {
        const blob = await fetchMyDocumentBlob(document.id)
        const contentType =
          document.contentType && document.contentType !== 'application/octet-stream'
            ? document.contentType
            : blob.type || 'application/octet-stream'
        const file = new File([blob], document.name, {
          type: contentType,
          lastModified: new Date(document.updatedAt).getTime() || Date.now(),
        })
        addFiles([file])
      } catch (error) {
        console.error('load my document for chat failed', document.name, error)
      }
    }
  } finally {
    importingMyDocuments.value = false
  }
  const added = pendingAttachments.value.length - beforeCount
  if (added > 0) {
    ElMessage.success(`已添加 ${added} 份文档到对话，发送后生效`)
  }
}

function onAttachmentPicked(event: Event) {
  const target = event.target as HTMLInputElement
  if (target.files?.length) addFiles(target.files)
  target.value = ''
}

function onDropFiles(event: DragEvent) {
  dragActive.value = false
  if (event.dataTransfer?.files?.length) addFiles(event.dataTransfer.files)
}

function onComposerPaste(event: ClipboardEvent) {
  const files = Array.from(event.clipboardData?.files ?? [])
  if (!files.length) return
  event.preventDefault()
  addFiles(files)
}

function addFiles(files: Iterable<File>) {
  let added = 0
  for (const file of files) {
    if (pendingAttachments.value.length >= MAX_ATTACHMENTS) {
      ElMessage.warning(`一次最多上传 ${MAX_ATTACHMENTS} 个附件`)
      break
    }
    if (file.size <= 0) {
      ElMessage.warning(`「${file.name}」是空文件，已跳过`)
      continue
    }
    if (file.size > MAX_ATTACHMENT_BYTES) {
      ElMessage.warning(`「${file.name}」超过 50 MB，已跳过`)
      continue
    }
    if (isImageFile(file) && file.size > MAX_INLINE_IMAGE_BYTES) {
      ElMessage.warning(`图片「${file.name}」超过 20 MB，已跳过`)
      continue
    }
    if (isImageFile(file)) {
      const currentImageBytes = pendingAttachments.value.reduce(
        (total, item) => total + (isImageFile(item.file) ? item.file.size : 0),
        0,
      )
      if (currentImageBytes + file.size > MAX_TOTAL_INLINE_IMAGE_BYTES) {
        ElMessage.warning('待发送图片总大小不能超过 24 MB')
        continue
      }
    }
    if (
      pendingAttachments.value.some(
        (item) => item.file.name === file.name && item.file.size === file.size,
      )
    ) {
      continue
    }
    const preview = isImageFile(file) ? URL.createObjectURL(file) : undefined
    if (preview) trackedObjectUrls.add(preview)
    pendingAttachments.value.push({
      id: newAttachmentId(),
      file,
      preview,
    })
    added += 1
  }
  if (added > 0) dragActive.value = false
}

function removePendingAttachment(id: string) {
  const index = pendingAttachments.value.findIndex((item) => item.id === id)
  if (index < 0) return
  const [removed] = pendingAttachments.value.splice(index, 1)
  if (removed.preview) {
    URL.revokeObjectURL(removed.preview)
    trackedObjectUrls.delete(removed.preview)
  }
}

function clearPendingAttachments() {
  for (const item of pendingAttachments.value) {
    if (item.preview) {
      URL.revokeObjectURL(item.preview)
      trackedObjectUrls.delete(item.preview)
    }
  }
  pendingAttachments.value = []
}

function newAttachmentId() {
  return globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

function isImageFile(file: File) {
  if (file.type.startsWith('image/')) return true
  return /\.(png|jpe?g|gif|webp|bmp|svg)$/i.test(file.name)
}

function fileTypeLabel(name: string) {
  const dot = name.lastIndexOf('.')
  if (dot < 0 || dot === name.length - 1) return 'FILE'
  return name.slice(dot + 1).slice(0, 4).toUpperCase()
}

function formatBytes(size: number) {
  if (size < 1024) return `${size} B`
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`
  return `${(size / 1024 / 1024).toFixed(1)} MB`
}

function readFileAsDataUrl(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || ''))
    reader.onerror = () => reject(reader.error ?? new Error('读取图片失败'))
    reader.readAsDataURL(file)
  })
}

function normalizeImageDataUrl(raw: string, mimeType: string) {
  const comma = raw.indexOf(',')
  if (comma < 0) return raw
  return `data:${mimeType || 'image/png'};base64,${raw.slice(comma + 1)}`
}

function buildAttachmentPrompt(text: string, uploaded: UploadedAttachment[]) {
  if (!uploaded.length) return text
  const lines = uploaded.map((file, index) => {
    return `${index + 1}. ${file.name}（${file.mimeType}，${formatBytes(file.size)}）\n   工作区路径：${file.relativePath}`
  })
  return `${text}

[用户上传的附件]
${lines.join('\n')}

图片已作为多模态输入直接提供；其他文件请使用文件读取工具打开上述工作区路径后再回答。`
}

function openGoalDialog() {
  goalInput.value = sessionGoal.value
  goalDialogVisible.value = true
}

function selectKnowledgeBase(id: number) {
  if (!knowledgeBaseOptions.value.some((item) => item.id === id)) return
  selectedKnowledgeBaseId.value = id
  knowledgePopoverVisible.value = false
  plusDropdownRef.value?.handleClose?.()
  ElMessage.success(`已启用知识库「${selectedKnowledgeBase.value?.name ?? ''}」`)
}

function clearKnowledgeBase() {
  selectedKnowledgeBaseId.value = 0
  ElMessage.success('已移除知识库，当前对话不使用知识库')
}

function onPlusVisibleChange(visible: boolean) {
  if (!visible) {
    attachPopoverVisible.value = false
    knowledgePopoverVisible.value = false
    agentPopoverVisible.value = false
  }
}

async function selectChatAgent(id: number | null) {
  if (!sessionId.value) return
  try {
    const meta = await updateAgent(sessionId.value, id)
    sessionAgentId.value = meta.agentId ?? null
    agentPopoverVisible.value = false
    plusDropdownRef.value?.handleClose?.()
    ElMessage.success(id ? '已切换智能体' : '已恢复默认智能体')
  } catch {
    // 拦截器已提示
  }
}

function clearChatAgent() {
  void selectChatAgent(null)
}

function insertMentionTrigger() {
  const separator = input.value && !input.value.endsWith(' ') ? ' ' : ''
  input.value = `${input.value}${separator}@`
}

async function togglePlanMode() {
  if (!sessionId.value || planModeSaving.value) return
  planModeSaving.value = true
  try {
    const meta = await updatePlanMode(sessionId.value, !sessionPlanMode.value)
    sessionPlanMode.value = meta.planMode
    ElMessage.success(meta.planMode ? '已开启计划模式' : '已关闭计划模式')
  } catch {
    // 拦截器已提示
  } finally {
    planModeSaving.value = false
  }
}

async function saveGoal() {
  if (!sessionId.value) return
  try {
    const meta = await updateGoal(sessionId.value, goalInput.value)
    sessionGoal.value = meta.goal ?? ''
    goalDialogVisible.value = false
    ElMessage.success('目标已保存')
  } catch {
    // 拦截器已提示
  }
}

function startResize(event: MouseEvent) {
  event.preventDefault()
  const startX = event.clientX
  const startWidth = reviewWidth.value
  const onMove = (e: MouseEvent) => {
    const next = startWidth - (e.clientX - startX)
    const max = Math.max(240, window.innerWidth - 420)
    reviewWidth.value = Math.min(Math.max(next, 240), max)
  }
  const onUp = () => {
    window.removeEventListener('mousemove', onMove)
    window.removeEventListener('mouseup', onUp)
  }
  window.addEventListener('mousemove', onMove)
  window.addEventListener('mouseup', onUp)
}

onMounted(async () => {
  document.addEventListener('fullscreenchange', onFullscreenChange)
  window.addEventListener('message', onSandboxMessage)
  document.addEventListener('keydown', onBlockFullscreenKey)
  bodyRef.value?.addEventListener('click', onSandboxClick)
  await Promise.all([
    loadModelConfig(),
    loadPermissions(),
    loadKnowledgeBaseOptions(),
    loadCollaboraConfig(),
  ])
  customAgents.value = await listCustomAgents()
  loadSandboxInfo()
  const sid = route.query.sessionId as string | undefined
  if (sid) {
    activateSession(sid)
    await loadHistory(sid)
    await loadChanges()
    await openRequestedPreview()
    await openLatestArtifactIfNeeded()
    await loadSessionMeta(sid)
    void resumeDurableTurn()
    assignResultCards()
    await scrollToBottom(true)
  } else {
    await newSession()
  }
  window.clearInterval(interactionPollTimer)
  interactionPollTimer = window.setInterval(() => {
    void syncPendingInteractions()
  }, 3500)
})

onBeforeUnmount(() => {
  unregisterVoiceAdapter()
  cancelVoiceInput()
  speechPlaybackSession += 1
  speakingMessageIndex.value = null
  setCompanionSpeaking(false)
  window.speechSynthesis?.cancel()
  document.removeEventListener('fullscreenchange', onFullscreenChange)
  document.removeEventListener('keydown', onBlockFullscreenKey)
  window.removeEventListener('message', onSandboxMessage)
  bodyRef.value?.removeEventListener('click', onSandboxClick)
  cancelScheduledScroll()
  exitBlockFullscreen()
  window.clearInterval(streamElapsedTimer)
  window.clearInterval(interactionPollTimer)
  for (const timer of terminalRefreshTimers) window.clearTimeout(timer)
  terminalRefreshTimers = []
  window.clearTimeout(autoPreviewStopTimer)
  autoPreviewState.active = false
  for (const url of trackedObjectUrls) URL.revokeObjectURL(url)
  trackedObjectUrls.clear()
})

/**
 * 沙箱 iframe 的高度上报。
 *
 * <p>iframe 是 opaque origin，父页面读不到内容高度，只能靠 postMessage。
 * 这里用 event.source 反查具体是哪个 iframe，避免其它页面伪造消息。</p>
 */
function onSandboxMessage(event: MessageEvent) {
  const data = event.data as Record<string, unknown> | null
  if (!data || typeof data !== 'object') return
  const id = data[HEIGHT_MESSAGE_KEY]
  if (typeof id !== 'string') return
  const height = Number(data.height)
  if (!(height > 0) || height > 8000) return
  const overflow = data.overflow === true

  const frames = document.querySelectorAll<HTMLIFrameElement>('iframe[data-wb-id]')
  for (const frame of frames) {
    if (frame.dataset.wbId !== id || frame.contentWindow !== event.source) continue
    // 覆盖层全屏中、或刚退出全屏的布局过渡期，上报值不可信。
    if (
      frame.dataset.wbIgnore === '1' ||
      frame.closest('.sandbox-block')?.classList.contains('is-fullscreen')
    ) {
      return
    }
    // 记住内容真实高度，供样式与调试使用。
    frame.dataset.wbHeight = String(height)

    const current = frame.clientHeight
    const selfLocked = Math.abs(height - current) <= 2
    if (selfLocked) {
      // 内容用 height:100% 铺满（高度自锁）。若它其实溢出了，就逐级加高，
      // 最多加 4 次、封顶 900px，避免无限循环或把正文挤到屏幕外。
      if (overflow) {
        const grown = Number(frame.dataset.wbGrow ?? '0')
        if (grown < 4 && current < 900) {
          frame.dataset.wbGrow = String(grown + 1)
          frame.style.height = `${Math.min(Math.round(current * 1.35), 900)}px`
        }
      }
      return
    }
    frame.style.height = `${height}px`
    return
  }
}

/** 沙箱块工具栏：添加到对话、下载、全屏、重新运行。 */
function onSandboxClick(event: MouseEvent) {
  const target = event.target as HTMLElement | null
  if (!target) return

  const addBtn = target.closest('[data-block-add]')
  if (addBtn) {
    const block = addBtn.closest<HTMLElement>('.sandbox-block')
    if (block) addBlockToConversation(block)
    return
  }

  const downloadBtn = target.closest('[data-block-download]')
  if (downloadBtn) {
    const block = downloadBtn.closest<HTMLElement>('.sandbox-block')
    if (block) downloadSandboxBlock(block)
    return
  }

  const fsBtn = target.closest('[data-block-fullscreen]')
  if (fsBtn) {
    const block = fsBtn.closest<HTMLElement>('.sandbox-block')
    if (block) toggleBlockFullscreen(block)
    return
  }

  const reloadBtn = target.closest('[data-widget-reload]')
  if (reloadBtn) {
    const frame = reloadBtn.closest('.sandbox-block')?.querySelector('iframe')
    if (frame) frame.srcdoc = frame.srcdoc
  }
}

function sandboxBlockSource(block: HTMLElement) {
  const source = block.querySelector<HTMLTemplateElement>('.block-source')
  return source?.content.textContent ?? ''
}

function sandboxBlockFileName(block: HTMLElement) {
  const raw = block.dataset.blockTitle || 'html-content'
  const extension = block.dataset.blockKind === 'svg' ? 'svg' : 'html'
  const stem = raw
    .replace(/[\\/:*?"<>|\u0000-\u001f]/g, '_')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 80)
  return `${stem || 'content'}.${extension}`
}

function sandboxBlockMimeType(block: HTMLElement) {
  return block.dataset.blockKind === 'svg' ? 'image/svg+xml;charset=utf-8' : 'text/html;charset=utf-8'
}

/** 把当前 HTML/widget 的源码作为待发送附件加入本轮对话。 */
function addBlockToConversation(block: HTMLElement) {
  const source = sandboxBlockSource(block)
  if (!source.trim()) {
    ElMessage.warning('没有可添加的内容')
    return
  }
  const before = pendingAttachments.value.length
  addFiles([
    new File([source], sandboxBlockFileName(block), {
      type: sandboxBlockMimeType(block),
    }),
  ])
  if (pendingAttachments.value.length === before) return
  ElMessage.success('已添加到对话，发送消息时会作为附件上传')
  nextTick(() => {
    document.querySelector<HTMLTextAreaElement>('.chat-input textarea')?.focus()
  })
}

/** 下载模型输出的 HTML 源文件。 */
function downloadSandboxBlock(block: HTMLElement) {
  const source = sandboxBlockSource(block)
  if (!source.trim()) {
    ElMessage.warning('没有可下载的内容')
    return
  }
  const url = URL.createObjectURL(new Blob([source], { type: sandboxBlockMimeType(block) }))
  const link = document.createElement('a')
  link.href = url
  link.download = sandboxBlockFileName(block)
  link.click()
  window.setTimeout(() => URL.revokeObjectURL(url), 0)
}

/**
 * 沙箱块全屏：走浏览器原生 Fullscreen API，铺满整个显示器。
 *
 * <p>之前只靠 {@code :fullscreen} 伪类改样式，实测在 top layer 下尺寸规则会失效
 * （表现为「整屏变黑、内容缩在左上角」）。这里改为在 fullscreenchange 回调里
 * 用行内样式硬设尺寸，不依赖伪类，行为确定。</p>
 */
function toggleBlockFullscreen(block: HTMLElement) {
  if (document.fullscreenElement === block) {
    document.exitFullscreen().catch(() => {})
    return
  }
  if (!block.requestFullscreen) {
    ElMessage.warning('当前浏览器不支持全屏')
    return
  }
  block.requestFullscreen().catch(() => {
    ElMessage.warning('浏览器拒绝了全屏请求')
  })
}

/** 全屏时用行内样式铺满，退出时逐项还原。 */
function applyBlockFullscreen(block: HTMLElement) {
  const frame = block.querySelector('iframe')
  if (frame) {
    frame.dataset.fsPrevHeight = frame.style.height || ''
    frame.dataset.wbIgnore = '1'
  }
  block.style.cssText +=
    ';width:100vw;height:100vh;margin:0;border:none;border-radius:0;' +
    'display:flex;flex-direction:column;overflow:hidden;background:#fff;box-shadow:none'
  const bar = block.querySelector<HTMLElement>('.block-bar')
  if (bar) {
    bar.style.height = '36px'
  }
  if (frame) {
    frame.style.width = '100%'
    frame.style.height = '100vh'
    frame.style.minHeight = '0'
    frame.contentWindow?.postMessage({ [FULLSCREEN_MESSAGE_KEY]: true }, '*')
  }
}

function restoreBlockFullscreen(block: HTMLElement) {
  block.style.cssText = ''
  const bar = block.querySelector<HTMLElement>('.block-bar')
  if (bar) {
    bar.style.height = ''
  }
  const frame = block.querySelector('iframe')
  if (!frame) return
  frame.style.width = ''
  frame.style.minHeight = ''
  // 优先用内容真实高度还原，否则会停在默认高度上把内容裁掉。
  const restored = frame.dataset.wbHeight
    ? `${frame.dataset.wbHeight}px`
    : frame.dataset.fsPrevHeight || ''
  delete frame.dataset.fsPrevHeight
  frame.style.height = restored
  frame.contentWindow?.postMessage({ [FULLSCREEN_MESSAGE_KEY]: false }, '*')
  window.setTimeout(() => {
    delete frame.dataset.wbIgnore
  }, 600)
}

/** 全屏元素变化时同步所有沙箱块（含 Esc 退出、被浏览器打断的情况）。 */
function syncSandboxFullscreen() {
  for (const block of document.querySelectorAll<HTMLElement>('.sandbox-block')) {
    const isCurrent = document.fullscreenElement === block
    const marked = block.classList.contains('is-fullscreen')
    if (isCurrent && !marked) {
      block.classList.add('is-fullscreen')
      applyBlockFullscreen(block)
    } else if (!isCurrent && marked) {
      block.classList.remove('is-fullscreen')
      restoreBlockFullscreen(block)
    }
    block
      .querySelector('[data-block-fullscreen]')
      ?.setAttribute('aria-label', isCurrent ? '还原' : '放大')
    const label = block.querySelector<HTMLElement>('[data-block-fs-label]')
    if (label) label.textContent = isCurrent ? '还原' : '放大'
  }
}

/** 退出所有沙箱块全屏（组件卸载时调用）。 */
function exitBlockFullscreen() {
  if (document.fullscreenElement?.classList.contains('sandbox-block')) {
    document.exitFullscreen().catch(() => {})
  }
}

function onBlockFullscreenKey(event: KeyboardEvent) {
  // 真全屏下浏览器一般会自己处理 Esc，这里兜底。
  if (event.key === 'Escape' && document.fullscreenElement) exitBlockFullscreen()
}

async function loadSandboxInfo() {
  try {
    sandboxInfo.value = await getSandboxInfo()
  } catch {
    sandboxInfo.value = null
  }
}

watch(
  () => route.query.sessionId,
  async (sid) => {
    if (sid && sid !== sessionId.value) {
      closeAllPanelTabs()
      activateSession(sid as string)
      selectedKnowledgeBaseId.value = 0
      cancelRequested.value = false
      terminalTurnHandled = ''
      for (const timer of terminalRefreshTimers) window.clearTimeout(timer)
      terminalRefreshTimers = []
      resetAnswerStream()
      resetThinkingStream()
      streamCitations.value = []
      resetProcessTimeline()
      streamSteps.value = []
      await loadHistory(sid as string)
      await loadChanges()
      await openRequestedPreview()
      await openLatestArtifactIfNeeded()
      await loadSessionMeta(sid as string)
      void resumeDurableTurn()
      assignResultCards()
      await scrollToBottom(true)
    } else if (!sid && sessionId.value) {
      newSession()
    }
  },
)

watch(
  () => route.query.previewPath,
  async (path) => {
    if (typeof path === 'string' && path) {
      await loadChanges()
      await openRequestedPreview()
    }
  },
)

watch(changes, () => {
  assignResultCards()
  hideProcessScriptTabs()
})
watch(messages, () => assignResultCards())

async function loadHistory(sessionId: string) {
  try {
    const records = await getTrajectory(sessionId)
    const ordered = records
      .filter(
        (r) =>
          (r.type === 'message' || r.type === 'steps' || r.type === 'turn' || r.type === 'citations') &&
          (r.source === 'user' || r.source === 'assistant'),
      )
      .sort((a, b) => a.timestamp - b.timestamp || a.seq - b.seq)
    const canonicalTurns = new Set(
      ordered
        .filter((record) => record.type === 'turn' && record.data?.turnId)
        .map((record) => String(record.data.turnId)),
    )
    const history: ChatMessage[] = []
    const stepsByTurn = new Map<string, LoopStep[]>()
    const citationsByTurn = new Map<string, KnowledgeCitation[]>()
    const assistantByTurn = new Map<string, ChatMessage>()
    let lastUserAt = 0
    let currentAssistant: ChatMessage | undefined
    let currentTurnKey = ''
    for (const r of ordered) {
      if (r.source === 'user') {
        lastUserAt = r.timestamp
        history.push({
          role: 'user' as const,
          content: cleanUserHistoryText((r.data?.text as string) ?? ''),
          attachments: normalizeHistoryAttachments(r.data?.attachments),
          timestamp: r.timestamp,
        })
        currentAssistant = undefined
        currentTurnKey = ''
        continue
      }

      const turnKey = String(r.data?.turnId ?? '')
      if (r.type === 'citations') {
        const citations = normalizeKnowledgeCitations(r.data?.citations)
        if (citations.length && turnKey) citationsByTurn.set(turnKey, citations)
        continue
      }
      if (r.type === 'steps') {
        if (canonicalTurns.has(turnKey)) continue
        const steps = normalizeHistorySteps(r.data?.steps)
        if (steps?.length && turnKey) stepsByTurn.set(turnKey, steps)
        continue
      }
      if (r.type === 'message' && canonicalTurns.has(turnKey)) continue
      const text = String(r.data?.text ?? '')
      const thinking = String(r.data?.thinking ?? '')
      const steps = normalizeHistorySteps(r.data?.steps)
      const timeline = normalizeProcessTimeline(r.data?.timeline)
      const citations = (turnKey ? citationsByTurn.get(turnKey) : undefined) ?? []
      if (
        currentAssistant &&
        (turnKey ? turnKey === currentTurnKey : currentTurnKey === '')
      ) {
        if (text.trim()) currentAssistant.content = text
        if (thinking) currentAssistant.thinking = thinking
        if (steps?.length) currentAssistant.steps = steps
        if (timeline.length) currentAssistant.timeline = timeline
        if (citations.length) currentAssistant.citations = citations
        currentAssistant.timestamp = r.timestamp
        currentAssistant.durationMs = lastUserAt
          ? Math.max(0, r.timestamp - lastUserAt)
          : undefined
        continue
      }

      currentTurnKey = turnKey
      currentAssistant = {
        role: 'assistant' as const,
        content: text,
        timestamp: r.timestamp,
        durationMs: lastUserAt ? Math.max(0, r.timestamp - lastUserAt) : undefined,
        // 历史消息默认收起整段执行过程，点击“用时”后再查看。
        thinkingExpanded: false,
        steps,
        timeline: timeline.length ? timeline : undefined,
        citations: citations.length ? citations : undefined,
      }
      history.push(currentAssistant)
      if (turnKey) assistantByTurn.set(turnKey, currentAssistant)
    }
    for (const [turnKey, steps] of stepsByTurn) {
      const assistant = assistantByTurn.get(turnKey)
      if (assistant) {
        assistant.steps = steps
      }
    }
    for (const [turnKey, citations] of citationsByTurn) {
      const assistant = assistantByTurn.get(turnKey)
      if (assistant) assistant.citations = citations
    }
    for (const message of history) {
      if (message.role !== 'assistant' || message.timeline?.length) continue
      const timeline = legacyProcessTimeline(
        message.thinking ?? '',
        message.steps as unknown as Array<Record<string, unknown>> | undefined,
      )
      if (timeline.length) {
        message.timeline = timeline
        message.thinkingExpanded = false
      }
    }
    messages.value = history.filter(
      (message) =>
        message.role === 'user' ||
        !!message.content.trim() ||
        !!message.thinking ||
        !!message.steps?.length ||
        !!message.citations?.length,
    )
  } catch {
    messages.value = []
  }
}

function cleanUserHistoryText(text: string) {
  const attachmentMarker = text.indexOf('[用户上传的附件]')
  let visible = attachmentMarker >= 0 ? text.slice(0, attachmentMarker) : text
  visible = visible.split('\n图片已作为多模态输入')[0]
  return visible.trim() || text.trim()
}

function normalizeHistoryAttachments(value: unknown): ChatMessageAttachment[] | undefined {
  if (!Array.isArray(value)) return undefined
  const attachments = value
    .map((item) => item as Record<string, unknown>)
    .map((item) => ({
      attachmentId: String(item.attachmentId ?? ''),
      name: String(item.name ?? '附件'),
      size: Number(item.size ?? 0),
      mimeType: String(item.mimeType ?? ''),
      relativePath: String(item.relativePath ?? ''),
    }))
    .filter((item) => item.name)
  return attachments.length ? attachments : undefined
}

function normalizeHistorySteps(value: unknown): LoopStep[] | undefined {
  if (!Array.isArray(value)) return undefined
  const steps = value
    .map((item, index) => {
      const raw = item as Record<string, unknown>
      const kind = raw.kind === 'model' || raw.kind === 'confirm' ? raw.kind : 'tool'
      const status =
        raw.status === 'running' || raw.status === 'done' || raw.status === 'error'
          ? raw.status
          : 'done'
      const toolName = raw.toolName as string | undefined
      const args = raw.args as string | undefined
      const oldTitle = (raw.title as string) ?? ''

      // 历史记录里存的是旧文案（「模型调用 · N → M tokens」「工具结果」），
      // 这里统一迁移成动作名 + 摘要的展示方式，避免新旧两条消息长得不一样。
      let title: string
      let note = (raw.note as string) ?? ''
      if (kind === 'model') {
        title = '模型推理'
        if (!note) {
          const match = oldTitle.match(/(\d+)\s*→\s*(\d+)/)
          if (match) note = `${match[1]} → ${match[2]} tokens`
        }
      } else if (kind === 'confirm') {
        title = '等待确认'
      } else {
        title = toolName ? toolActionLabel(toolName) : oldTitle || '调用工具'
        note = stepSummary(args, toolName) || note
      }

      return {
        id: Number(raw.id ?? index + 1),
        kind,
        title,
        note: note || undefined,
        toolCallId: raw.toolCallId as string | undefined,
        toolName,
        args,
        result: raw.result as string | undefined,
        status,
        expanded: false,
      } as LoopStep
    })
    .filter((step) => step.title)
  return steps.length ? steps : undefined
}

async function loadModelConfig() {
  currentConfig.value = await getModelConfig()
}

async function loadKnowledgeBaseOptions() {
  try {
    const list = await listKnowledgeBases()
    knowledgeBaseOptions.value = list
    if (
      selectedKnowledgeBaseId.value &&
      !list.some((item) => item.id === selectedKnowledgeBaseId.value)
    ) {
      selectedKnowledgeBaseId.value = 0
    }
  } catch {
    knowledgeBaseOptions.value = []
  }
}

async function newSession() {
  const res = await request.post<{ sessionId: string }>('/sessions/create')
  reviewVisible.value = false
  closeAllPanelTabs()
  activateSession(res.sessionId)
  cancelRequested.value = false
  terminalTurnHandled = ''
  for (const timer of terminalRefreshTimers) window.clearTimeout(timer)
  terminalRefreshTimers = []
  messages.value = []
  clearPendingAttachments()
  pendingImage.value = ''
  resetAnswerStream()
  resetThinkingStream()
  streamSteps.value = []
  changes.value = []
  selectedSeq.value = 0
  selectedKnowledgeBaseId.value = 0
  await loadSessionMeta(res.sessionId)
}

async function ensureSession() {
  if (sessionId.value) return
  const res = await request.post<{ sessionId: string }>('/sessions/create')
  activateSession(res.sessionId)
  await loadSessionMeta(res.sessionId)
}

async function send() {
  if (cancelRequested.value) {
    ElMessage.warning('正在取消当前任务，请等待取消完成')
    return
  }
  const text = input.value.trim()
  const selected = [...pendingAttachments.value]
  const drawing = pendingImage.value || undefined
  if ((!text && !selected.length && !drawing) || streaming.value || uploading.value) return

  uploading.value = true
  try {
    await ensureSession()
    const uploaded: UploadedAttachment[] = []
    for (const item of selected) {
      uploaded.push(await uploadAttachment(item.file, sessionId.value))
    }

    const images: string[] = []
    for (let i = 0; i < selected.length; i += 1) {
      const item = selected[i]
      const meta = uploaded[i]
      if (!meta?.image || !INLINE_IMAGE_TYPES.has(meta.mimeType.toLowerCase())) continue
      const raw = await readFileAsDataUrl(item.file)
      images.push(normalizeImageDataUrl(raw, meta.mimeType))
    }
    if (drawing) images.push(drawing)

    const displayText =
      text || (selected.length || drawing ? '请分析我上传的内容。' : '')
    const promptText = buildAttachmentPrompt(displayText, uploaded)
    messages.value.push({
      role: 'user',
      content: displayText,
      image: drawing,
      attachments: selected.map((item) => ({
        name: item.file.name,
        size: item.file.size,
        preview: item.preview,
      })),
      timestamp: Date.now(),
    })
    resetChatFollow()
    void scrollToBottom()

    input.value = ''
    pendingImage.value = ''
    pendingAttachments.value = []
    const submitFingerprint = `${displayText}|${uploaded.map((item) => item.relativePath).join('|')}`
    const requestId = beginDurableAction(
      sessionId.value,
      'submit',
      submitFingerprint,
    )
    // 上传阶段已经结束；后续模型执行不能再显示“上传中”。
    uploading.value = false
    const succeeded = await run(
      promptText,
      images.length ? images : undefined,
      requestId,
      displayText,
      uploaded,
      selectedKnowledgeBaseId.value || undefined,
    )
    if (succeeded) {
      completeDurableAction(
        sessionId.value,
        'submit',
        submitFingerprint,
        requestId,
      )
    }
  } catch {
    // 上传失败时保留待发送附件，便于重试。
  } finally {
    uploading.value = false
  }
}

watch(input, (value) => {
  const match = /@([^\s@]*)$/.exec(value)
  if (match && sessionWorkspace.value) {
    mentionOpen.value = true
    mentionIndex.value = 0
    loadMentionFiles(match[1])
  } else {
    mentionOpen.value = false
  }
})

async function loadMentionFiles(q: string) {
  try {
    mentionFiles.value = await listSessionFiles(sessionId.value, q)
  } catch {
    mentionFiles.value = []
  }
}

function pickMention(file: WorkspaceFile) {
  input.value = input.value.replace(/@([^\s@]*)$/, '@' + file.rel + ' ')
  mentionOpen.value = false
}

function onEnter() {
  if (mentionOpen.value && mentionFiles.value.length) {
    pickMention(mentionFiles.value[mentionIndex.value])
    return
  }
  send()
}

function toggleVoiceInput() {
  if (voiceTranscribing.value) return
  if (!canUseVoiceInput.value) {
    ElMessage.warning('当前账号没有语音识别权限')
    return
  }
  if (voiceRequesting.value) {
    cancelVoiceInput()
    return
  }
  if (voiceListening.value) {
    stopVoiceInput()
    return
  }
  voiceError.value = ''
  startVoiceInput()
}

watch(
  voiceListening,
  (active) => {
    if (!active) return
    nextTick(() => {
      document.querySelector<HTMLTextAreaElement>('.chat-input textarea')?.focus()
      scrollToBottom()
    })
  },
  { immediate: true },
)

function onArrow(delta: number) {
  if (!mentionOpen.value || mentionFiles.value.length === 0) return
  const size = mentionFiles.value.length
  mentionIndex.value = (mentionIndex.value + delta + size) % size
}

function addLoopStep(step: Omit<LoopStep, 'id'>) {
  const item: LoopStep = {
    ...step,
    id: ++stepSeq,
    expanded: step.expanded ?? (step.kind === 'tool' ? false : undefined),
  }
  streamSteps.value.push(item)
  scrollToBottom()
  return item
}

function resetProcessTimeline() {
  streamTimeline.value = []
  streamUserOpenedGroups.value = []
}

function updateExpandedGroups(groups: string[] | undefined, key: string, open: boolean) {
  const next = new Set(groups ?? [])
  if (open) next.add(key)
  else next.delete(key)
  return next.size ? [...next] : undefined
}

function setStreamToolGroupOpen(key: string, open: boolean) {
  streamUserOpenedGroups.value = updateExpandedGroups(streamUserOpenedGroups.value, key, open) ?? []
}

function setMessageToolGroupOpen(message: ChatMessage, key: string, open: boolean) {
  message.expandedTimelineGroups = updateExpandedGroups(message.expandedTimelineGroups, key, open)
}

/** 把当前已经流出的可见文本固定为时间线中的一段过程说明。 */
function promoteVisibleProgressToTimeline() {
  if (pendingAnswerText) {
    streamText.value += pendingAnswerText
    pendingAnswerText = ''
  }
  const text = streamText.value.trim()
  if (!text) return
  const last = streamTimeline.value[streamTimeline.value.length - 1]
  if (!(last?.kind === 'text' && last.text === text)) {
    streamTimeline.value.push({
      id: `progress-text-${++stepSeq}`,
      kind: 'text',
      text,
      status: 'done',
    })
  }
  resetAnswerStream()
}

function timelineValue(value: unknown) {
  if (value == null) return ''
  if (typeof value === 'string') return value
  try {
    return JSON.stringify(value)
  } catch {
    return String(value)
  }
}

/** 按 toolCallId 原位更新工具时间线，使状态更新不破坏工具组的位置。 */
function upsertTimelineTool(data: AgentEventData, forcedStatus?: ProcessTimelineEntry['status']) {
  finishActiveThinking()
  promoteVisibleProgressToTimeline()
  const callId = String(data.toolCallId ?? data.callId ?? data.id ?? '')
  let entry = callId
    ? streamTimeline.value.find((item) => item.kind === 'tool' && item.toolCallId === callId)
    : streamTimeline.value[streamTimeline.value.length - 1]
  const toolName = String(data.toolName ?? data.toolCallName ?? data.name ?? entry?.toolName ?? '')
  if (!entry || entry.kind !== 'tool') {
    entry = {
      id: callId ? `tool:${callId}` : `tool:${++stepSeq}`,
      kind: 'tool',
      toolCallId: callId || undefined,
      toolName: toolName || undefined,
      status: forcedStatus ?? 'running',
    }
    streamTimeline.value.push(entry)
  }
  if (toolName) entry.toolName = toolName
  const args = timelineValue(data.arguments ?? data.args)
  if (args) entry.args = args
  const result = timelineValue(data.content ?? data.result ?? data.output)
  if (result) entry.result = result
  const rawStatus = String(data.status ?? '')
  if (forcedStatus) entry.status = forcedStatus
  else if (['SUCCEEDED', 'COMPLETED'].includes(rawStatus)) entry.status = 'done'
  else if (['FAILED', 'DENIED', 'CANCELLED', 'UNKNOWN'].includes(rawStatus)) entry.status = 'error'
  else if (['REQUESTED', 'RUNNING', 'WAITING'].includes(rawStatus)) entry.status = 'running'
  if (entry.status !== 'running') {
    entry.note =
      entry.note ||
      stepSummary(entry.args ?? '', entry.toolName)
  }
  scrollToBottom()
  return entry
}

function findLoopStep(toolCallId?: string) {
  if (!toolCallId) return undefined
  for (let i = streamSteps.value.length - 1; i >= 0; i -= 1) {
    if (streamSteps.value[i].toolCallId === toolCallId) return streamSteps.value[i]
  }
  return undefined
}

function lastLoopStep(kind: LoopStep['kind']) {
  for (let i = streamSteps.value.length - 1; i >= 0; i -= 1) {
    if (streamSteps.value[i].kind === kind) return streamSteps.value[i]
  }
  return undefined
}

/** 把工具名翻译成人话动作，和 WorkBuddy 的过程日志一致。 */
function toolActionLabel(toolName?: string) {
  const name = (toolName ?? '').toLowerCase()
  if (!name) return '调用工具'
  if (name.includes('request_human_action') || name.includes('human_action')) {
    return '请求人工执行'
  }
  if (name.includes('exec') || name.includes('shell') || name.includes('bash')) return '运行命令'
  if (name.includes('read')) return '读取文件'
  if (name.includes('write') || name.includes('create')) return '写入文件'
  if (name.includes('edit') || name.includes('replace') || name.includes('patch')) return '编辑文件'
  if (name.includes('web_search')) return '联网搜索'
  if (name.includes('fetch') || name.includes('http') || name.includes('web')) return '抓取网页'
  if (name.includes('list') || name.includes('ls') || name.includes('glob')) return '浏览文件'
  if (name.includes('grep') || name.includes('search')) return '搜索内容'
  if (name.includes('memory')) return '检索记忆'
  if (name.includes('subagent') || name.includes('agent')) return '委派子智能体'
  return '调用工具'
}

/** 从工具参数里提取能说明“具体做了什么”的摘要。 */
function stepSummary(args?: string, toolName?: string) {
  if (!args) return ''
  const name = (toolName ?? '').toLowerCase()
  try {
    const parsed = JSON.parse(args) as Record<string, unknown>
    const text = (value: unknown) =>
      typeof value === 'string' && value.trim() ? value.trim() : ''
    const command = text(parsed.command) || text(parsed.cmd) || text(parsed.script)
    const path =
      text(parsed.path) || text(parsed.file_path) || text(parsed.filepath)
    const query = text(parsed.query) || text(parsed.pattern) || text(parsed.prompt)
    const url = text(parsed.url)

    if (name.includes('exec') || name.includes('shell') || name.includes('bash')) {
      if (command) return shorten(command, 180)
    }
    if (name.includes('read') || name.includes('list') || name.includes('glob')) {
      if (path) return shorten(path, 160)
      if (query) return shorten(query, 160)
    }
    if (name.includes('write') || name.includes('edit') || name.includes('replace') || name.includes('patch')) {
      const content =
        text(parsed.content) ||
        text(parsed.new_string) ||
        text(parsed.newText) ||
        text(parsed.old_string)
      if (content) return shorten(content, 180)
      if (path) return shorten(path, 160)
    }
    if (name.includes('grep') || name.includes('search')) {
      if (query && path) return shorten(`${query} · ${path}`, 180)
      if (query) return shorten(query, 160)
    }
    if (name.includes('fetch') || name.includes('http') || name.includes('web')) {
      if (url) return shorten(url, 160)
    }

    const pick = command || path || url || query
    if (pick) return shorten(pick, 180)
    const first = Object.values(parsed).find((v) => typeof v === 'string')
    return typeof first === 'string' ? shorten(first, 180) : ''
  } catch {
    return shorten(args.trim(), 180)
  }
}

function shorten(text: string, max: number) {
  const oneLine = text.replace(/\s+/g, ' ')
  return oneLine.length > max ? `${oneLine.slice(0, max)}…` : oneLine
}

function resetThinkingStream() {
  window.clearTimeout(thinkingFlushTimer)
  thinkingFlushTimer = 0
  pendingThinking = ''
  streamThinking.value = ''
  activeThinkingEntry = null
}

function appendThinkingDelta(delta: string) {
  if (!delta) return
  pendingThinking += delta
  if (thinkingFlushTimer) return
  thinkingFlushTimer = window.setTimeout(() => {
    thinkingFlushTimer = 0
    flushThinkingStream()
  }, 80)
}

function flushThinkingStream() {
  if (thinkingFlushTimer) {
    window.clearTimeout(thinkingFlushTimer)
    thinkingFlushTimer = 0
  }
  if (!pendingThinking) return
  streamThinking.value += pendingThinking
  pendingThinking = ''
  if (!streamThinking.value.trim()) return
  if (!activeThinkingEntry || !streamTimeline.value.includes(activeThinkingEntry)) {
    streamTimeline.value.push({
      id: `thinking:${++stepSeq}`,
      kind: 'thinking',
      text: '',
      status: 'running',
    })
    // 取回响应式代理，后续增量修改才会触发页面更新。
    activeThinkingEntry = streamTimeline.value[streamTimeline.value.length - 1]
  }
  activeThinkingEntry.text = streamThinking.value
  scrollToBottom()
}

/** 结束当前思考块；下一段思考会创建新的折叠项，保留真实顺序。 */
function finishActiveThinking() {
  flushThinkingStream()
  if (!activeThinkingEntry) {
    pendingThinking = ''
    streamThinking.value = ''
    return
  }
  if (activeThinkingEntry.text?.trim()) {
    activeThinkingEntry.status = 'done'
  } else {
    const index = streamTimeline.value.indexOf(activeThinkingEntry)
    if (index >= 0) streamTimeline.value.splice(index, 1)
  }
  activeThinkingEntry = null
  pendingThinking = ''
  streamThinking.value = ''
}

function hasThinkingTimelineEntry() {
  return streamTimeline.value.some(
    (entry) => entry.kind === 'thinking' && Boolean(entry.text?.trim()),
  )
}

function resetAnswerStream() {
  window.clearTimeout(answerFlushTimer)
  answerFlushTimer = 0
  pendingAnswerText = ''
  streamText.value = ''
}

function appendAnswerDelta(delta: string) {
  if (!delta) return
  finishActiveThinking()
  pendingAnswerText += delta
  scheduleAnswerFlush()
}

function scheduleAnswerFlush() {
  if (answerFlushTimer) return
  answerFlushTimer = window.setTimeout(flushAnswerStream, 16)
}

function flushAnswerStream() {
  answerFlushTimer = 0
  if (!pendingAnswerText) {
    return
  }
  // 模型可能在一个网络分片里突然送达数百字；按帧平滑释放，避免视觉上一次性出现。
  const take = Math.max(6, Math.min(32, Math.ceil(pendingAnswerText.length / 36)))
  streamText.value += pendingAnswerText.slice(0, take)
  pendingAnswerText = pendingAnswerText.slice(take)
  scrollToBottom()
  if (pendingAnswerText) scheduleAnswerFlush()
}

function reconcileAnswerText(text: string) {
  const received = streamText.value + pendingAnswerText
  if (!received.trim()) {
    streamText.value = text
    return
  }
  if (text === received) return
  if (text.startsWith(received)) {
    pendingAnswerText += text.slice(received.length)
    scheduleAnswerFlush()
    return
  }
  // committed 文本是最终事实；只有增量与最终值不一致时才整体纠正。
  resetAnswerStream()
  streamText.value = text
}

/** 校验后端引用事件，避免异常历史数据影响回答渲染。 */
function normalizeKnowledgeCitations(raw: unknown): KnowledgeCitation[] {
  if (!Array.isArray(raw)) return []
  const seen = new Set<string>()
  const citations: KnowledgeCitation[] = []
  for (const value of raw) {
    if (!value || typeof value !== 'object') continue
    const item = value as Record<string, unknown>
    const knowledgeBaseId = Number(item.knowledgeBaseId)
    const documentId = Number(item.documentId)
    const documentName = typeof item.documentName === 'string' ? item.documentName.trim() : ''
    if (
      !Number.isFinite(knowledgeBaseId) ||
      knowledgeBaseId <= 0 ||
      !Number.isFinite(documentId) ||
      documentId <= 0 ||
      !documentName
    ) {
      continue
    }
    const key = `${knowledgeBaseId}:${documentId}`
    if (seen.has(key)) continue
    seen.add(key)
    citations.push({
      index: Number(item.index) || citations.length + 1,
      knowledgeBaseId,
      documentId,
      documentName,
      chunkIndex: Number.isFinite(Number(item.chunkIndex)) ? Number(item.chunkIndex) : 0,
      excerpt: typeof item.excerpt === 'string' ? item.excerpt : '',
      score: Number.isFinite(Number(item.score)) ? Number(item.score) : 0,
    })
  }
  return citations
}

/** 点击回答下方的引用后，读取该文档实际入库的全部分块内容。 */
async function openCitation(citation: KnowledgeCitation) {
  citationDocumentMeta.value = citation
  citationDocumentChunks.value = []
  citationDocumentError.value = ''
  citationDialogVisible.value = true
  citationDocumentLoading.value = true
  try {
    citationDocumentChunks.value = await listKnowledgeDocumentChunks(
      citation.knowledgeBaseId,
      citation.documentId,
    )
  } catch (error) {
    citationDocumentError.value = `无法读取文档内容：${extractErrorMessage(error)}`
  } finally {
    citationDocumentLoading.value = false
  }
}

interface DurableStreamContext {
  sessionId: string
  revision: number
  threadId?: string
  turnId?: string
}

/** SSE 回调必须同时匹配启动时的会话代次和 Durable 标识，旧连接不能污染当前会话。 */
function isStreamContextCurrent(context: DurableStreamContext) {
  return isCurrentSession(context.sessionId, context.revision)
}

function handleStreamEvent(
  event: string,
  data: AgentEventData,
  context?: DurableStreamContext,
) {
  if (context) {
    if (!isStreamContextCurrent(context)) return
    if (typeof data.sessionId === 'string' && data.sessionId && data.sessionId !== context.sessionId) {
      return
    }
    if (typeof data.threadId === 'string' && data.threadId && context.threadId && data.threadId !== context.threadId) {
      return
    }
    if (typeof data.turnId === 'string' && data.turnId && context.turnId && data.turnId !== context.turnId) {
      return
    }
  }
  if (typeof data.threadId === 'string' && data.threadId) {
    durableThreadId.value = data.threadId
  }
  if (typeof data.turnId === 'string' && data.turnId) {
    if (data.turnId !== durableTurnId.value) terminalTurnHandled = ''
    durableTurnId.value = data.turnId
  }
  const type = (data.type ?? event).toString()

  // 思考增量由 onThinkingDelta 写入可折叠的深度思考时间线。
  if (type === 'THINKING_DELTA' || type === 'THINKING_BLOCK_DELTA') {
    promoteVisibleProgressToTimeline()
  } else if (type === 'TOOL_UPDATED') {
    upsertTimelineTool(data)
  } else if (
    type === 'TOOL_CALL_START' ||
    event === 'toolCallStartEvent'
  ) {
    upsertTimelineTool(data, 'running')
  } else if (type === 'TOOL_RESULT_END' || event === 'toolResultEndEvent') {
    const rawState = String(data.state ?? data.status ?? '').toUpperCase()
    upsertTimelineTool(data, rawState.includes('SUCCESS') ? 'done' : 'error')
  }

  if (type === 'MESSAGE_STARTED') {
    finishActiveThinking()
    // 模型调用工具前输出的可见说明属于过程时间线；新的消息块开始时先归档上一段。
    promoteVisibleProgressToTimeline()
    resetAnswerStream()
    scrollToBottom()
  } else if (type === 'KNOWLEDGE_CITATIONS') {
    streamCitations.value = normalizeKnowledgeCitations(data.content)
    scrollToBottom()
  }

  if (type === 'INTERACTION.REQUESTED' || type === 'TURN.WAITING') {
    window.setTimeout(() => void syncPendingInteractions(), 150)
  } else if (
    type === 'TURN_SUCCEEDED' ||
    type === 'TURN_FAILED' ||
    type === 'TURN_CANCELLED'
  ) {
    cancelRequested.value = false
    nativeToolBlockers.value = []
    pendingInteractions.value = []
    interactionDialogVisible.value = false
    if (
      type === 'TURN_SUCCEEDED' &&
      terminalTurnHandled !== durableTurnId.value &&
      desktopNotificationsAllowed(notificationSettings.turnCompleteMode)
    ) {
      const sessionTitle =
        harness.sessions.find((item) => item.sessionId === sessionId.value)?.title ?? '当前对话'
      notifyDesktop('任务已完成', `${sessionTitle} 已完成本轮执行`, `complete-${durableTurnId.value}`)
      terminalTurnHandled = durableTurnId.value
    }
  } else if (type === 'TURN_STARTED' || type === 'TURN_QUEUED') {
    cancelRequested.value = false
  }

  if (type === 'MESSAGE_COMPLETED') {
    finishActiveThinking()
    // committed 文本用于校对，但保留平滑增量队列，避免完成时整段跳出。
    if (typeof data.text === 'string' && data.text.trim()) {
      reconcileAnswerText(data.text)
    }
    scrollToBottom()
  } else if (type === 'TOOL_UPDATED') {
    const callId = data.toolCallId as string | undefined
    let step = findLoopStep(callId)
    if (!step) {
      step = addLoopStep({
        kind: 'tool',
        title: toolActionLabel(data.toolName),
        toolCallId: callId,
        toolName: data.toolName,
        args: '',
        result: '',
        status: 'running',
      })
    }
    if (data.arguments && step.args !== undefined) {
      step.args =
        typeof data.arguments === 'string'
          ? data.arguments
          : JSON.stringify(data.arguments)
    }
    if (data.content) {
      step.result =
        typeof data.content === 'string' ? data.content : JSON.stringify(data.content)
    }
    if (data.status === 'SUCCEEDED') step.status = 'done'
    else if (
      data.status === 'FAILED' ||
      data.status === 'DENIED' ||
      data.status === 'CANCELLED' ||
      data.status === 'UNKNOWN'
    )
      step.status = 'error'
    if (data.status && data.status !== 'REQUESTED' && data.status !== 'RUNNING') {
      step.note = stepSummary(step.args, step.toolName) || step.note
    }
    if (
      notificationSettings.companionNotifications &&
      data.toolName === 'await_job' &&
      ['SUCCEEDED', 'FAILED', 'CANCELLED'].includes(String(data.status ?? '')) &&
      desktopNotificationsAllowed('unfocused')
    ) {
      notifyDesktop(
        data.status === 'SUCCEEDED' ? '子智能体任务已完成' : '子智能体任务已结束',
        '点击返回对话查看执行结果',
        `companion-${data.toolCallId ?? durableTurnId.value}`,
      )
    }
    scrollToBottom()
  } else if (type === 'MODEL_CALL_START') {
    finishActiveThinking()
    addLoopStep({ kind: 'model', title: '模型推理', status: 'running' })
  } else if (type === 'MODEL_CALL_END') {
    finishActiveThinking()
    const step = lastLoopStep('model')
    if (step) {
      const usage = (data.usage ?? data.output ?? {}) as Record<string, unknown>
      const input = Number(usage.inputTokens ?? 0)
      const output = Number(usage.outputTokens ?? 0)
      step.title = '模型推理'
      if (input || output) step.note = `${input} → ${output} tokens`
      step.status = 'done'
      scrollToBottom()
    }
  } else if (type === 'TOOL_CALL_START') {
    const toolName = (data.toolCallName ?? data.toolName ?? data.name ?? '工具') as string
    addLoopStep({
      kind: 'tool',
      title: toolActionLabel(toolName),
      toolCallId: data.toolCallId as string,
      toolName,
      args: '',
      result: '',
      status: 'running',
    })
  } else if (type === 'TOOL_CALL_DELTA') {
    const step = findLoopStep(data.toolCallId as string)
    if (step) {
      step.args = `${step.args ?? ''}${data.delta ?? ''}`
      scrollToBottom()
    }
  } else if (type === 'TOOL_CALL_END') {
    const step = findLoopStep(data.toolCallId as string)
    if (step) {
      step.title = toolActionLabel(step.toolName)
      step.note = stepSummary(step.args, step.toolName) || step.note
      scrollToBottom()
    }
  } else if (type === 'TOOL_RESULT_START') {
    const step = findLoopStep(data.toolCallId as string)
    if (step) {
      step.result = ''
      scrollToBottom()
    }
  } else if (type === 'TOOL_RESULT_TEXT_DELTA') {
    const step = findLoopStep(data.toolCallId as string)
    if (step) {
      step.result = `${step.result ?? ''}${data.delta ?? ''}`
      scrollToBottom()
    }
  } else if (type === 'TOOL_RESULT_END') {
    const step = findLoopStep(data.toolCallId as string)
    if (step) {
      const state = String(data.state ?? '').toLowerCase()
      step.status = state === 'success' ? 'done' : 'error'
      step.title = toolActionLabel(step.toolName)
      step.note = stepSummary(step.args, step.toolName) || step.note
      scrollToBottom()
    }
  } else if (type === 'REQUIRE_USER_CONFIRM') {
    addLoopStep({ kind: 'confirm', title: '等待确认', status: 'running' })
  }
}

async function run(
  text: string,
  images?: string[],
  requestId?: string,
  displayText?: string,
  attachments: UploadedAttachment[] = [],
  knowledgeBaseId?: number,
) {
  const runSessionId = sessionId.value
  const runThreadId = durableThreadId.value || 'main'
  const runRevision = activeSessionRevision
  const streamContext: DurableStreamContext = {
    sessionId: runSessionId,
    revision: runRevision,
    threadId: runThreadId,
  }
  const stillCurrent = () =>
    isStreamContextCurrent(streamContext) && (durableThreadId.value || 'main') === runThreadId
  const startedAt = Date.now()
  let finalized = false
  let errorMessage = ''
  beginAutoPreview()
  cancelRequested.value = false
  nativeToolBlockers.value = []
  streaming.value = true
  resetChatFollow()
  void scrollToBottom()
  resetAnswerStream()
  resetThinkingStream()
  streamCitations.value = []
  resetProcessTimeline()
  streamSteps.value = []
  toolStatus.value = ''
  streamElapsedMs.value = 0
  window.clearInterval(streamElapsedTimer)
  streamElapsedTimer = window.setInterval(() => {
    streamElapsedMs.value = Date.now() - startedAt
  }, 1000)
  const ctrl = new AbortController()
  controller.value = ctrl
  const poll = window.setInterval(() => {
    void loadChanges()
    refreshSessionList()
  }, 1500)
  const eventIds = durableEventIds.get(runSessionId) ?? new Set<string>()
  durableEventIds.set(runSessionId, eventIds)
  let cursor =
    durableCursors.get(runSessionId) ||
    localStorage.getItem(`harness-durable-cursor:${runSessionId}`) ||
    undefined
  let retryCount = 0
  const actualRequestId = requestId || newRequestId()

  // 收到 AGENT_END 后立即定稿并断开 SSE，避免界面卡在“流式中”
  const finish = () => {
    if (finalized) return
    finalized = true
    if (!stillCurrent()) return
    finalize(Date.now() - startedAt)
    streaming.value = false
  }

  try {
    while (true) {
      try {
        await streamAgentChat({
          message: text,
          displayText: displayText || text,
          sessionId: runSessionId,
          images,
          attachments: attachments.map((attachment) => ({
            attachmentId: attachment.attachmentId,
            name: attachment.name,
            mimeType: attachment.mimeType,
            size: attachment.size,
            relativePath: attachment.relativePath,
          })),
          knowledgeBaseId,
          requestId: actualRequestId,
          cursor,
          seenEventIds: eventIds,
          signal: ctrl.signal,
          handlers: {
            onEvent(event, data) {
              handleStreamEvent(event, data, streamContext)
            },
            onThinkingStart() {
              if (!stillCurrent()) return
              finishActiveThinking()
              resetThinkingStream()
              scrollToBottom()
            },
            onThinkingDelta(delta) {
              if (!stillCurrent()) return
              appendThinkingDelta(delta)
            },
            onThinkingEnd() {
              if (!stillCurrent()) return
              finishActiveThinking()
              scrollToBottom()
            },
            onDelta(delta) {
              if (!stillCurrent()) return
              appendAnswerDelta(delta)
              scrollToBottom()
            },
            onToolCall(name) {
              if (!stillCurrent()) return
              toolStatus.value = name
              scrollToBottom()
            },
            onToolEnd() {
              if (!stillCurrent()) return
              toolStatus.value = ''
            },
            onConfirm() {
              ElMessage.warning('该操作需要人工确认')
            },
            onMessageCompleted(data) {
              handleStreamEvent('durableEvent', data, streamContext)
            },
            onCursor(value) {
              if (value) {
                cursor = value
                durableCursors.set(runSessionId, value)
                localStorage.setItem(`harness-durable-cursor:${runSessionId}`, value)
              }
            },
            onDone() {
              finish()
            },
            onError(err) {
              console.error(err)
              errorMessage = err instanceof Error ? err.message : String(err)
            },
          }
        })
        break
      } catch (error) {
        if (ctrl.signal.aborted || retryCount >= 1) throw error
        retryCount += 1
        errorMessage = ''
        await new Promise((resolve) => window.setTimeout(resolve, 600))
      }
    }
      if (
        stillCurrent() &&
        errorMessage &&
        !streamText.value.trim() &&
        !streamThinking.value.trim() &&
        !hasThinkingTimelineEntry()
      ) {
      messages.value.push({
        role: 'assistant',
        content: `执行失败：${shorten(errorMessage, 500)}`,
        timestamp: Date.now(),
        durationMs: Date.now() - startedAt,
      })
    }
    finish()
    return true
  } catch (error) {
    if (!ctrl.signal.aborted && stillCurrent()) {
      if (
        streamText.value.trim() ||
        streamThinking.value.trim() ||
        hasThinkingTimelineEntry() ||
        streamSteps.value.length
      ) {
        finish()
      } else {
        messages.value.push({
          role: 'assistant',
          content: `请求失败，请重试${errorMessage ? `：${shorten(errorMessage, 500)}` : ''}`,
          timestamp: Date.now(),
          durationMs: Date.now() - startedAt,
          thinkingExpanded: false,
        })
      }
    }
    return false
  } finally {
    window.clearInterval(poll)
    if (stillCurrent()) {
      window.clearInterval(streamElapsedTimer)
      streaming.value = false
      resetAnswerStream()
      resetThinkingStream()
      streamCitations.value = []
      resetProcessTimeline()
      streamSteps.value = []
      toolStatus.value = ''
      refreshChangesSoon()
      refreshSessionList()
      stopAutoPreviewSoon()
    }
    if (controller.value === ctrl) {
      controller.value = null
    }
  }
}

function refreshSessionList() {
  harness.loadSessions().catch(() => {
    // 会话列表刷新失败不打断当前流。
  })
}

function newRequestId() {
  return globalThis.crypto?.randomUUID?.() ?? `${Date.now()}-${Math.random().toString(16).slice(2)}`
}

/**
 * 流结束后补拉几次变更记录。
 *
 * 沙箱交付物是在沙箱释放时才导出并登记为文件变更的，可能晚于 SSE 结束，
 * 所以这里延迟再拉两次，保证产物卡片能及时出现。
 */
function refreshChangesSoon() {
  loadChanges()
  window.setTimeout(loadChanges, 1200)
  window.setTimeout(loadChanges, 3200)
}

function finalize(durationMs = 0) {
  finishActiveThinking()
  if (pendingAnswerText) {
    streamText.value += pendingAnswerText
    pendingAnswerText = ''
  }
  const content = streamText.value.trim()
  const steps = streamSteps.value.length ? [...streamSteps.value] : undefined
  const citations = streamCitations.value.length ? [...streamCitations.value] : undefined
  const timeline = streamTimeline.value.length
    ? streamTimeline.value.map((entry) => ({ ...entry }))
    : undefined
  const expandedTimelineGroups = streamUserOpenedGroups.value.length
    ? [...streamUserOpenedGroups.value]
    : undefined
  if (content || timeline?.length || citations?.length) {
    messages.value.push({
      role: 'assistant',
      content,
      timestamp: Date.now(),
      durationMs,
      // 本轮结束后整体收起过程区，只保留用时摘要和最终回答。
      thinkingExpanded: false,
      steps,
      timeline,
      expandedTimelineGroups,
      citations,
    })
  }
  resetAnswerStream()
  resetThinkingStream()
  streamCitations.value = []
  resetProcessTimeline()
  streamSteps.value = []
  scrollToBottom()
}

async function queueCurrentTask() {
  if (cancelRequested.value) {
    ElMessage.warning('正在取消当前任务，请等待取消完成')
    return
  }
  const text = input.value.trim()
  if (!text || queueing.value) return
  await ensureSession()
  const threadId = durableThreadId.value || 'main'
  const fingerprint = `queue|${threadId}|${text}`
  const requestId = beginDurableAction(sessionId.value, 'submit', fingerprint)
  queueing.value = true
  try {
    await retryChatAction(() =>
      submitDurableTurn(sessionId.value, threadId, requestId, text),
    )
    completeDurableAction(
      sessionId.value,
      'submit',
      fingerprint,
      requestId,
    )
    messages.value.push({
      role: 'user',
      content: text,
      timestamp: Date.now(),
    })
    input.value = ''
    await scrollToBottom(true)
    ElMessage.success('后续任务已排队')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '任务排队失败')
  } finally {
    queueing.value = false
  }
}

async function steerCurrentTurn() {
  if (cancelRequested.value) {
    ElMessage.warning('正在取消当前任务，请等待取消完成')
    return
  }
  const text = input.value.trim()
  if (!text) {
    ElMessage.warning('请输入要补充的说明')
    return
  }
  if (!sessionId.value || !durableTurnId.value) {
    ElMessage.warning('当前没有可补充说明的 Durable Turn')
    return
  }
  const turnId = durableTurnId.value
  const fingerprint = `steer|${turnId}|${text}`
  const requestId = beginDurableAction(sessionId.value, 'steer', fingerprint)
  steering.value = true
  try {
    await retryChatAction(() =>
      controlDurableTurn(
        sessionId.value,
        durableThreadId.value || 'main',
        turnId,
        'steer',
        { text },
        requestId,
      ),
    )
    completeDurableAction(sessionId.value, 'steer', fingerprint, requestId)
    input.value = ''
    ElMessage.success('补充说明已受理')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '补充说明失败')
  } finally {
    steering.value = false
  }
}

async function cancelCurrentTurn() {
  if (cancelRequested.value) return
  if (!sessionId.value || !durableTurnId.value) {
    ElMessage.warning('当前没有可取消的 Durable Turn')
    return
  }
  try {
    await ElMessageBox.confirm('取消当前任务？已发出的外部工具操作会等待结清。', '取消任务', {
      type: 'warning',
    })
  } catch {
    return
  }
  const turnId = durableTurnId.value
  const fingerprint = `cancel|${turnId}`
  const requestId = beginDurableAction(sessionId.value, 'cancel', fingerprint)
  cancelling.value = true
  try {
    await retryChatAction(() =>
      controlDurableTurn(
        sessionId.value,
        durableThreadId.value || 'main',
        turnId,
        'cancel',
        {},
        requestId,
      ),
    )
    completeDurableAction(sessionId.value, 'cancel', fingerprint, requestId)
    cancelRequested.value = true
    ElMessage.success('取消请求已受理，正在等待当前操作安全终止')
    await syncPendingInteractions()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '取消失败')
  } finally {
    cancelling.value = false
  }
}

async function reconcileNativeToolBlockers() {
  if (
    reconcilingNativeTool.value ||
    !sessionId.value ||
    !durableTurnId.value ||
    !nativeToolBlockers.value.length
  ) {
    return
  }
  const callIds = [
    ...new Set(
      nativeToolBlockers.value
        .map((item) => item.targetId ?? '')
        .filter(Boolean),
    ),
  ]
  if (!callIds.length) return
  try {
    await ElMessageBox.confirm(
      '这会把无法确认结果的原工具调用按“已取消/错误”结清，不会重新执行。请先确认对应的外部操作已经停止。',
      '结清未知工具结果',
      { type: 'warning' },
    )
  } catch {
    return
  }
  const turnId = durableTurnId.value
  const threadId = durableThreadId.value || 'main'
  reconcilingNativeTool.value = true
  try {
    for (const callId of callIds) {
      const fingerprint = `reconcile-tool|${turnId}|${callId}`
      const requestId = beginDurableAction(sessionId.value, 'tool', fingerprint)
      await retryChatAction(() =>
        reconcileDurableCancelledTool(
          sessionId.value,
          threadId,
          turnId,
          requestId,
          callId,
          '执行实例已丢失，原工具结果无法确认；按用户取消结清，未重新执行。',
          `chat-cancel:${sessionId.value}:${turnId}:${callId}`,
        ),
      )
      completeDurableAction(sessionId.value, 'tool', fingerprint, requestId)
    }
    nativeToolBlockers.value = []
    ElMessage.success('已提交工具结果核实，正在结清取消')
    await syncPendingInteractions()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '未知工具结果结清失败')
  } finally {
    reconcilingNativeTool.value = false
  }
}

async function retryChatAction<T>(action: () => Promise<T>): Promise<T> {
  try {
    return await action()
  } catch (firstError) {
    const status = httpStatus(firstError)
    // 4xx 是确定性业务结果，重复提交只会产生冲突；仅重试网络错误和服务端异常。
    if (status !== undefined && status < 500) throw firstError
    await new Promise((resolve) => window.setTimeout(resolve, 500))
    try {
      return await action()
    } catch {
      throw firstError
    }
  }
}

function isChatNearBottom(el: HTMLElement) {
  return el.scrollHeight - el.scrollTop - el.clientHeight <= BOTTOM_FOLLOW_THRESHOLD
}

function onChatBodyScroll() {
  const el = bodyRef.value
  if (!el) return
  autoFollowOutput = isChatNearBottom(el)
}

function cancelScheduledScroll() {
  if (!scrollBottomFrame) return
  window.cancelAnimationFrame(scrollBottomFrame)
  scrollBottomFrame = 0
}

function resetChatFollow() {
  autoFollowOutput = true
  cancelScheduledScroll()
}

async function scrollToBottom(force = false) {
  if (force) autoFollowOutput = true
  await nextTick()
  if (!autoFollowOutput || scrollBottomFrame) return
  // 同一帧内的多次增量合并成一次滚动写入，避免每条命令都触发页面跳动。
  scrollBottomFrame = window.requestAnimationFrame(() => {
    scrollBottomFrame = 0
    const el = bodyRef.value
    if (!el || !autoFollowOutput) return
    el.scrollTop = el.scrollHeight
  })
}
</script>

<style scoped>
.chat {
  height: 100%;
  display: flex;
  gap: 0;
  background: var(--bg-page);
}
.chat-card {
  flex: 1;
  min-width: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
}
.review-panel {
  flex-shrink: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
  background: var(--bg-card);
  border-left: 1px solid var(--line);
  overflow: hidden;
}
.review-panel:fullscreen {
  width: 100vw !important;
  max-width: 100vw;
  border-left: none;
}

.splitter {
  width: 8px;
  flex-shrink: 0;
  cursor: col-resize;
  background: transparent;
  border-radius: 4px;
}

.splitter:hover {
  background: var(--bg-hover);
}
.panel-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  height: 44px;
  padding: 0 10px 0 14px;
  border-bottom: 1px solid var(--line-soft);
  flex-shrink: 0;
}
.panel-toolbar-title {
  display: flex;
  align-items: baseline;
  gap: 8px;
  min-width: 0;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-1);
}
.panel-counter {
  font-size: 12px;
  font-weight: 400;
  color: var(--text-3);
}
.panel-toolbar-actions {
  display: inline-flex;
  align-items: center;
  gap: 2px;
}
.panel-icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  padding: 0;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--text-2);
  cursor: pointer;
}
.panel-icon-btn svg {
  width: 18px;
  height: 18px;
}
.panel-icon-btn:hover {
  background: var(--bg-hover);
}
.panel-toggle-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 24px;
  padding: 0;
  border: 1px solid var(--line);
  border-radius: 4px;
  background: var(--bg-card);
  color: var(--text-2);
  cursor: pointer;
}
.panel-toggle-btn:hover {
  border-color: var(--brand);
  background: var(--bg-hover);
}
.panel-toggle-icon {
  width: 16px;
  height: 16px;
}
.browser-toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 58px;
  flex-shrink: 0;
  padding: 0 12px;
  border-bottom: 1px solid var(--line-soft);
  background: var(--bg-card);
}
.browser-nav,
.browser-actions {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
}
.browser-icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  color: var(--text-3);
}
.browser-icon-btn svg {
  width: 18px;
  height: 18px;
}
.browser-address {
  display: flex;
  align-items: center;
  flex: 1;
  min-width: 0;
  height: 36px;
  padding: 0 13px;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--bg-input);
  color: var(--text-3);
  font-size: 13px;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.browser-close-btn {
  color: var(--text-3);
}
.browser-empty {
  display: flex;
  flex: 1;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  min-height: 0;
  padding-bottom: 7%;
  background: var(--bg-card);
  color: var(--text-3);
}
.browser-empty-icon {
  width: 48px;
  height: 48px;
  margin-bottom: 2px;
}
.browser-empty p {
  margin: 0;
  color: var(--text-3);
  font-size: 12.5px;
  line-height: 1.5;
}

/* 右侧预览 */
/* 多文件标签栏：可横向滚动，激活标签浮起 */
.preview-tabs {
  display: flex;
  align-items: center;
  gap: 2px;
  flex-shrink: 0;
  padding: 6px 8px 0;
  overflow-x: auto;
  overflow-y: hidden;
  background: var(--bg-card-muted);
  border-bottom: 1px solid var(--line-soft);
  scrollbar-width: none;
}
.preview-tabs::-webkit-scrollbar {
  height: 0;
}
.preview-tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
  max-width: 190px;
  height: 30px;
  padding: 0 6px 0 10px;
  border: 1px solid transparent;
  border-bottom: none;
  border-radius: 7px 7px 0 0;
  color: var(--text-2);
  font-size: 12.5px;
  cursor: pointer;
  user-select: none;
}
.preview-tab:hover {
  background: var(--bg-hover);
}
.preview-tab.active {
  background: var(--bg-card);
  border-color: var(--line);
  color: var(--text-1);
  font-weight: 500;
  /* 用底部白线盖住标签栏的分隔线，做出「连到内容区」的效果 */
  box-shadow: 0 1px 0 var(--bg-card);
}
.preview-tab-name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.preview-tab-close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  width: 16px;
  height: 16px;
  padding: 0;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--text-3);
  cursor: pointer;
}
.preview-tab-close svg {
  width: 11px;
  height: 11px;
}
.preview-tab-close:hover {
  background: var(--bg-hover);
  color: var(--text-1);
}
.preview-body {
  position: relative;
  flex: 1;
  min-height: 0;
  overflow: auto;
  background: var(--bg-page);
}
.preview-loading {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  min-height: 220px;
  padding: 24px;
  color: var(--text-2);
  font-size: 13px;
  text-align: center;
}
.preview-loading-overlay {
  position: absolute;
  z-index: 3;
  inset: 0;
  background: var(--bg-page);
}
.preview-loading-overlay strong {
  display: block;
  color: var(--text-1);
  font-size: 14px;
  font-weight: 600;
}
.preview-loading-overlay p {
  margin: 8px 0 0;
  color: var(--text-3);
  font-size: 12px;
}
.collabora-frame {
  background: #fff;
}
.preview-frame {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  border: 0;
  background: var(--bg-card);
  display: block;
}
.preview-image {
  display: block;
  max-width: 100%;
  height: auto;
  margin: 0 auto;
  background: var(--bg-card);
}
.preview-video {
  display: block;
  width: auto;
  max-width: 100%;
  max-height: 100%;
  margin: 0 auto;
  border-radius: 6px;
  background: #000;
}
.preview-doc {
  min-height: 100%;
  padding: 20px 22px;
  background: var(--bg-card);
  font-size: 13px;
  line-height: 1.7;
  color: var(--text-1);
  word-break: break-word;
}
.preview-doc :deep(h1),
.preview-doc :deep(h2),
.preview-doc :deep(h3) {
  margin: 18px 0 10px;
  font-weight: 600;
  line-height: 1.35;
}
.preview-doc :deep(h1) {
  font-size: 20px;
}
.preview-doc :deep(h2) {
  font-size: 17px;
}
.preview-doc :deep(h3) {
  font-size: 15px;
}
.preview-doc :deep(p) {
  margin: 10px 0;
}
.preview-doc :deep(ul),
.preview-doc :deep(ol) {
  margin: 10px 0;
  padding-left: 22px;
}
.preview-doc :deep(li) {
  margin: 4px 0;
}
.preview-doc :deep(table) {
  width: 100%;
  border-collapse: collapse;
  margin: 12px 0;
  font-size: 12px;
}
.preview-doc :deep(th),
.preview-doc :deep(td) {
  border: 1px solid var(--line);
  padding: 6px 10px;
  text-align: left;
}
.preview-doc :deep(th) {
  background: var(--bg-card-muted);
  font-weight: 600;
}
.preview-doc :deep(pre) {
  margin: 12px 0;
  padding: 12px 14px;
  border-radius: 8px;
  background: var(--code-bg);
  overflow-x: auto;
}
.preview-doc :deep(code) {
  font-family: Consolas, monospace;
  font-size: 12px;
}
.preview-doc :deep(blockquote) {
  margin: 12px 0;
  padding: 4px 14px;
  border-left: 3px solid var(--line);
  color: var(--text-2);
}
.preview-doc :deep(img) {
  max-width: 100%;
}
.preview-text {
  margin: 0;
  padding: 16px;
  background: var(--bg-card);
  font-family: Consolas, monospace;
  font-size: 12px;
  line-height: 1.6;
  color: var(--text-1);
  white-space: pre-wrap;
  word-break: break-word;
}
.preview-fallback {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  height: 100%;
  padding: 32px 20px;
  color: var(--text-3);
  font-size: 13px;
  text-align: center;
}
.preview-fallback-icon {
  font-size: 34px;
  color: #c0c4cc;
}
.preview-fallback-actions {
  display: flex;
  gap: 8px;
  margin-top: 4px;
}
.review-diff {
  flex: 1;
  margin: 0;
  overflow: auto;
  font-family: Consolas, Monaco, 'Courier New', monospace;
  font-size: 12px;
  line-height: 1.5;
  padding: 8px 12px;
  white-space: pre;
}
/* 面板内滚动条统一压细，避免在窄栏里显得像一道边框 */
.review-panel ::-webkit-scrollbar {
  width: 8px;
  height: 8px;
}
.review-panel ::-webkit-scrollbar-track {
  background: transparent;
}
.review-panel ::-webkit-scrollbar-thumb {
  border-radius: 4px;
  background: rgba(31, 35, 41, 0.16);
}
.review-panel ::-webkit-scrollbar-thumb:hover {
  background: rgba(31, 35, 41, 0.28);
}
.review-panel ::-webkit-scrollbar-corner {
  background: transparent;
}
/* diff 行：短行撑满整宽（背景成条），长行按内容延展（配合父级横向滚动） */
.diff-add,
.diff-del,
.diff-ctx {
  display: block;
  box-sizing: border-box;
  width: max-content;
  min-width: 100%;
  padding-right: 12px;
}
.diff-add {
  color: #2da44e;
  background: #eaf7ec;
}
.diff-del {
  color: #cf222e;
  background: #fdecef;
}
.diff-ctx {
  color: #57606a;
}
.chat-header {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 12px;
}
.chat-title {
  white-space: nowrap;
}
.demo-offer {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  min-width: 0;
  color: var(--text-2);
  font-size: 12.5px;
  line-height: 1.6;
}
.demo-promo-red {
  color: #dc2626;
  font-weight: 800;
  letter-spacing: 0.01em;
}
.demo-offer a {
  margin-left: 2px;
  color: var(--brand);
  font-weight: 650;
  text-decoration: none;
}
.demo-offer a:hover {
  text-decoration: underline;
}
.header-actions {
  margin-left: auto;
  display: flex;
  gap: 8px;
}
.digital-human-btn.active {
  color: #fff;
  border-color: #147f8b;
  background: #147f8b;
}
.chat-card :deep(.el-card__body) {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
}
.chat-body {
  flex: 1;
  overflow-y: auto;
  padding: 4px;
  /* 始终为滚动条预留空间，避免流式输出让滚动条忽隐忽现时整列卡片左右抖动。 */
  scrollbar-gutter: stable;
}
.msg-row {
  display: flex;
  margin-bottom: 12px;
}
.msg-row.user {
  justify-content: flex-end;
}
.msg-row.assistant {
  justify-content: flex-start;
  position: relative;
  padding-left: 58px;
}
.assistant-avatar {
  position: absolute;
  top: 0;
  left: 0;
  display: grid;
  width: 46px;
  height: 46px;
  place-items: center;
  padding: 0;
  border: 0;
  background: transparent;
  overflow: visible;
}
.assistant-avatar :deep(.mini-companion) {
  transform: scale(1.18);
  filter: drop-shadow(0 3px 7px rgba(24, 75, 120, 0.18));
}

.assistant-avatar.is-executing {
  animation: assistant-avatar-spin 0.45s linear infinite;
  will-change: transform;
}

@keyframes assistant-avatar-spin {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}

@media (prefers-reduced-motion: reduce) {
  .assistant-avatar.is-executing {
    animation: none;
  }
}
.msg-stack {
  max-width: 92%;
  display: flex;
  flex-direction: column;
  min-width: 0;
  align-items: flex-start;
  /* 消息整体按内容高度撑开，避免长内容被上层 flex 压扁 */
  flex: 0 0 auto;
}
.msg-row.assistant .msg-stack {
  /* 助手消息使用稳定列宽：卡片尺寸不再跟随流式文本的宽度一起伸缩。 */
  width: 100%;
}
.msg-row.user .msg-stack {
  align-items: flex-end;
}
.msg-meta {
  display: flex;
  align-items: center;
  gap: 4px;
  margin: 0 0 6px 2px;
  color: var(--text-3);
  font-size: 12px;
}
.msg-meta.clickable {
  cursor: pointer;
  user-select: none;
}
.msg-meta.clickable:hover {
  color: var(--text-2);
}
/* Codex 式对话排版：没有头像、气泡和边框，过程说明与工具活动直接排在正文列中。 */
.msg-row.assistant.codex-process {
  margin-bottom: 30px;
  padding-left: 58px;
}
.codex-process .msg-stack {
  width: 100%;
  max-width: 860px;
}
.codex-process .msg-meta {
  gap: 6px;
  margin: 0 0 6px;
  color: #8b8f94;
  font-size: 13px;
}
.codex-process.streaming .meta-spinner {
  display: none;
}
.codex-process .process-timeline-panel {
  margin: 0;
  padding: 0;
}
.codex-process .live-timeline-panel {
  margin: 0;
  padding: 0;
}
.codex-process .bubble {
  width: 100%;
  max-width: 100%;
  margin-top: 6px;
  padding: 0;
  border-radius: 0;
  background: transparent !important;
  color: var(--text-1);
  font-size: 15px;
  line-height: 1.9;
}
.codex-process .streaming-bubble {
  margin-top: 0;
}
.codex-process .markdown-body :deep(p) {
  margin: 10px 0;
}
.codex-process .answer-citations {
  width: 100%;
  max-width: 860px;
  margin-top: 18px;
}
.codex-process .message-footer {
  margin-top: 12px;
}
.thinking-chevron {
  font-size: 12px;
  transition: transform 0.18s ease;
}
.thinking-chevron.expanded {
  transform: rotate(180deg);
}
.thinking-block {
  width: 100%;
  margin: 0 0 8px;
  padding: 10px 12px;
  border-left: 2px solid var(--line);
  border-radius: 0 8px 8px 0;
  background: var(--bg-card-muted);
  color: var(--text-2);
}
.thinking-block.streaming {
  border-left-color: var(--brand);
}
.thinking-title {
  margin-bottom: 4px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-3);
}
.thinking-text {
  max-height: 260px;
  overflow-y: auto;
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 12.5px;
  line-height: 1.65;
}
.thinking-wait {
  margin: 0 0 6px 2px;
  line-height: 1.6;
}
.thinking-wait-shimmer {
  display: inline-block;
  color: var(--text-3);
  font-size: 14px;
}
@supports ((-webkit-background-clip: text) or (background-clip: text)) {
  .thinking-wait-shimmer {
    color: transparent;
    background-image: linear-gradient(
      90deg,
      var(--text-3) 0%,
      var(--text-3) 34%,
      var(--text-1) 50%,
      var(--text-3) 66%,
      var(--text-3) 100%
    );
    background-position: 100% 0;
    background-size: 220% 100%;
    background-clip: text;
    -webkit-background-clip: text;
    -webkit-text-fill-color: transparent;
    animation: thinking-wait-shimmer 1.8s linear infinite;
  }
}
@keyframes thinking-wait-shimmer {
  0% {
    background-position: 100% 0;
  }
  100% {
    background-position: 0% 0;
  }
}
.artifacts-link {
  display: inline-flex;
  align-items: center;
  gap: 2px;
  margin-top: 10px;
  padding: 2px 0;
  border: none;
  background: transparent;
  color: var(--text-2);
  font-size: 13px;
  cursor: pointer;
}
.artifacts-link:hover {
  color: var(--brand);
}

.message-footer {
  display: flex;
  width: 100%;
  align-items: center;
  gap: 14px;
  margin-top: 8px;
  padding: 2px 2px 0;
}

.message-actions {
  display: flex;
  align-items: center;
  gap: 11px;
  flex: none;
}

.message-action {
  display: inline-grid;
  width: 24px;
  height: 24px;
  place-items: center;
  padding: 0;
  border: 0;
  border-radius: 5px;
  background: transparent;
  color: var(--text-3);
  cursor: pointer;
  transition: background 150ms ease, color 150ms ease, transform 150ms ease;
}

.message-action svg {
  width: 20px;
  height: 20px;
}

.message-action:hover {
  background: var(--bg-hover);
  color: var(--text-1);
}

.message-action:active {
  transform: scale(0.94);
}

.message-action.active {
  color: var(--brand);
  background: var(--brand-tint);
}

.message-action:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.message-footer-meta {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 14px;
  margin-left: auto;
}

.message-model {
  min-width: 0;
  max-width: 300px;
  overflow: hidden;
  color: var(--text-3);
  font-size: 11.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.message-time {
  flex: none;
  color: var(--text-3);
  font-size: 12px;
  white-space: nowrap;
}

@media (max-width: 720px) {
  .message-model {
    display: none;
  }
}

.artifact-list {
  flex: 1;
  overflow-y: auto;
  padding: 6px 0;
}
.artifact-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 14px;
  cursor: pointer;
}
.artifact-item:hover {
  background: var(--bg-hover);
}
.artifact-item-icon {
  flex-shrink: 0;
  font-size: 18px;
  color: var(--text-3);
}
.artifact-item-info {
  flex: 1;
  min-width: 0;
}
.artifact-item-name {
  font-size: 13px;
  color: var(--text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.artifact-item-meta {
  margin-top: 2px;
  font-size: 12px;
  color: var(--text-3);
}
.bubble {
  width: fit-content;
  max-width: 100%;
  padding: 10px 14px;
  border-radius: 8px;
  font-size: 14px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}
/* 含沙箱块（iframe）的气泡必须满宽：fit-content 下 iframe 会退回 300px 固有宽度，
   3D / 交互内容就会被挤在一个小方框里。 */
.msg-row .bubble:has(.sandbox-block),
.msg-row .bubble:has(.svg-block) {
  width: 100%;
}
.msg-row .bubble.has-rich-block {
  width: 100%;
  min-width: 0;
}
.answer-citations {
  max-width: 100%;
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px solid var(--line-soft);
}

.streaming-citations {
  margin-top: 8px;
}

.answer-citations-label {
  margin-bottom: 7px;
  color: var(--text-3);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.02em;
}

.answer-citation-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.answer-citation-chip {
  display: inline-flex;
  max-width: min(340px, 100%);
  align-items: center;
  gap: 7px;
  padding: 7px 10px;
  border: 1px solid #e2e8f0;
  border-radius: 9px;
  background: #f8fafc;
  color: var(--text-2);
  font: inherit;
  font-size: 11.5px;
  line-height: 1.25;
  cursor: pointer;
  transition:
    border-color 150ms ease,
    background-color 150ms ease,
    color 150ms ease,
    box-shadow 150ms ease;
}

.answer-citation-chip .el-icon {
  flex: none;
  color: #c2413b;
  font-size: 15px;
}

.answer-citation-chip span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.answer-citation-chip:hover,
.answer-citation-chip:focus-visible {
  border-color: #99d9d2;
  background: #f0fdfa;
  color: var(--brand);
  box-shadow: 0 2px 8px rgba(15, 118, 110, 0.1);
  outline: none;
}

.citation-document {
  min-height: 160px;
}

.citation-document-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
  color: var(--text-3);
  font-size: 11px;
}

.citation-document-meta span {
  padding: 3px 8px;
  border-radius: 999px;
  background: #f1f5f9;
}

.citation-document-meta .citation-document-match {
  background: var(--brand-tint);
  color: var(--brand);
}

.citation-chunk-list {
  display: flex;
  max-height: 62vh;
  flex-direction: column;
  gap: 10px;
  overflow-y: auto;
  padding-right: 3px;
}

.citation-chunk-card {
  padding: 12px 14px;
  border: 1px solid var(--line-soft);
  border-radius: 10px;
  background: #fff;
}

.citation-chunk-card.is-cited {
  border-color: #99d9d2;
  background: linear-gradient(90deg, #f0fdfa 0%, #fff 65%);
  box-shadow: inset 3px 0 0 var(--brand);
}

.citation-chunk-card header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
  color: var(--text-3);
  font-size: 11px;
  font-weight: 600;
}

.citation-chunk-card.is-cited header span:last-child {
  color: var(--brand);
}

.citation-chunk-card pre {
  margin: 0;
  color: var(--text-1);
  font-family: inherit;
  font-size: 12.5px;
  line-height: 1.75;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.citation-document-empty {
  display: flex;
  min-height: 180px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: var(--text-3);
  font-size: 12px;
}

.citation-document-empty .el-icon {
  font-size: 28px;
}

.markdown-body {
  white-space: normal;
  min-width: 0;
}
.markdown-body :deep(> :first-child) {
  margin-top: 0;
}
.markdown-body :deep(> :last-child) {
  margin-bottom: 0;
}
.markdown-body :deep(p) {
  margin: 6px 0;
}
.markdown-body :deep(h1),
.markdown-body :deep(h2),
.markdown-body :deep(h3),
.markdown-body :deep(h4) {
  margin: 12px 0 6px;
  font-weight: 600;
  line-height: 1.35;
}
.markdown-body :deep(h1) {
  font-size: 18px;
}
.markdown-body :deep(h2) {
  font-size: 16px;
}
.markdown-body :deep(h3) {
  font-size: 15px;
}
.markdown-body :deep(ul),
.markdown-body :deep(ol) {
  margin: 6px 0;
  padding-left: 22px;
}
.markdown-body :deep(li) {
  margin: 2px 0;
}
.markdown-body :deep(code) {
  background: color-mix(in srgb, var(--text-1) 8%, transparent);
  padding: 1px 5px;
  border-radius: 4px;
  font-family: Consolas, Monaco, 'Courier New', monospace;
  font-size: 13px;
}
.markdown-body :deep(pre) {
  background: var(--code-bg);
  padding: 10px 12px;
  border-radius: 6px;
  overflow-x: auto;
  margin: 8px 0;
}
.markdown-body :deep(pre code),
.markdown-body :deep(.hljs) {
  background: transparent;
  padding: 0;
  font-size: 12.5px;
}
.markdown-body :deep(.svg-block) {
  margin: 10px 0;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--bg-card);
  overflow: hidden;
}
.markdown-body :deep(.svg-frame) {
  display: block;
  width: 100%;
  min-height: 60px;
  border: none;
  background: transparent;
}
.markdown-body :deep(.sandbox-block.is-fullscreen .svg-frame) {
  width: 100%;
  height: 100vh !important;
  min-height: 0;
  aspect-ratio: auto !important;
}
.markdown-body :deep(.svg-block-pending),
.markdown-body :deep(.svg-block-invalid) {
  padding: 14px;
  font-size: 13px;
  color: var(--text-2);
  background: var(--bg-card-muted);
}
.markdown-body :deep(.svg-block-invalid) {
  border-bottom-left-radius: 0;
  border-bottom-right-radius: 0;
}
/* HTML / widget 沙箱块：iframe 高度由内容 postMessage 上报 */
.markdown-body :deep(.sandbox-block) {
  display: flex;
  flex-direction: column;
  position: relative;
  width: 100%;
  min-width: 0;
  max-width: 100%;
  align-self: stretch;
  margin: 10px 0;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--bg-card);
  overflow: hidden;
  box-shadow: 0 1px 2px rgba(31, 35, 41, 0.04);
}
.markdown-body :deep(.sandbox-frame) {
  display: block;
  width: 100% !important;
  min-width: 100%;
  /* 起始高度给足：满屏布局（height:100%）的内容会锁在这个值上 */
  height: 420px;
  max-width: 100%;
  border: none;
  background: transparent;
  transition: height 0.14s ease;
}
/* 悬浮工具栏：默认隐藏，鼠标移入内容块后浮在右上角 */
.markdown-body :deep(.block-bar) {
  position: absolute;
  top: 8px;
  right: 8px;
  z-index: 8;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 2px;
  height: 32px;
  padding: 3px;
  border: 1px solid rgba(31, 61, 68, 0.12);
  border-radius: 9px;
  background: rgba(255, 255, 255, 0.94);
  box-shadow: 0 4px 14px rgba(31, 35, 41, 0.1);
  backdrop-filter: blur(8px);
  opacity: 0;
  visibility: hidden;
  pointer-events: none;
  transform: translateY(-4px);
  transition: opacity 0.14s ease, transform 0.14s ease, visibility 0.14s;
}
.markdown-body :deep(.sandbox-block:hover .block-bar),
.markdown-body :deep(.sandbox-block:focus-within .block-bar),
.markdown-body :deep(.sandbox-block.is-fullscreen .block-bar) {
  opacity: 1;
  visibility: visible;
  pointer-events: auto;
  transform: translateY(0);
}
.markdown-body :deep(.block-label) {
  display: none;
}
.markdown-body :deep(.block-label::before) {
  display: none;
}
.markdown-body :deep(.block-tools) {
  display: inline-flex;
  align-items: center;
  gap: 2px;
}
.markdown-body :deep(.block-btn) {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 4px;
  width: 26px;
  min-width: 26px;
  height: 26px;
  padding: 0;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: #667a82;
  font-size: 12px;
  cursor: pointer;
  transition: background 0.15s ease, border-color 0.15s ease, color 0.15s ease;
}
.markdown-body :deep(.block-action-btn) {
  padding: 0;
  white-space: nowrap;
}
.markdown-body :deep(.block-action-btn svg) {
  display: block;
  flex: 0 0 auto;
}
.markdown-body :deep(.block-btn:hover) {
  border-color: transparent;
  background: #edf5f6;
  color: #13717c;
}
/* 全屏按钮：图标要够大够深，否则在工具栏里几乎看不见 */
.markdown-body :deep(.block-fs-btn) {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  min-width: 26px;
  height: 26px;
  padding: 0;
  border-color: transparent;
  border-radius: 7px;
  background: transparent;
  color: #667a82;
  gap: 0;
  white-space: nowrap;
}
.markdown-body :deep(.block-fs-btn svg) {
  display: block;
  flex: 0 0 auto;
  width: 17px;
  height: 17px;
}
.markdown-body :deep(.block-fs-btn:hover) {
  color: var(--brand);
  border-color: transparent;
  background: var(--brand-tint);
}
.markdown-body :deep(.block-fs-btn:focus-visible) {
  outline: 2px solid var(--brand);
  outline-offset: 2px;
}
@media (max-width: 720px) {
  .markdown-body :deep(.block-action-btn span),
  .markdown-body :deep(.block-fs-btn [data-block-fs-label]) {
    display: none;
  }
  .markdown-body :deep(.block-action-btn),
  .markdown-body :deep(.block-fs-btn) {
    width: 28px;
    min-width: 28px;
    padding: 0;
  }
}
/* 全屏态：JS 会再补一层行内样式兜底，这里的规则主要用于避免首帧闪烁 */
.markdown-body :deep(.sandbox-block.is-fullscreen) {
  display: flex;
  flex-direction: column;
  width: 100vw;
  height: 100vh;
  margin: 0;
  border: none;
  border-radius: 0;
  background: var(--bg-card);
  overflow: hidden;
  box-shadow: none;
}
.markdown-body :deep(.sandbox-block.is-fullscreen .block-bar) {
  top: 10px;
  right: 10px;
  height: 36px;
  background: color-mix(in srgb, var(--bg-card) 98%, transparent);
}
.markdown-body :deep(.sandbox-block.is-fullscreen .sandbox-frame) {
  width: 100%;
  height: 100vh !important;
  min-height: 0;
  transition: none;
}
/* 全屏按钮图标随状态切换 */
.markdown-body :deep(.block-fs-btn .fs-exit) {
  display: none;
}
.markdown-body :deep(.sandbox-block.is-fullscreen .block-fs-btn .fs-enter) {
  display: none;
}
.markdown-body :deep(.sandbox-block.is-fullscreen .block-fs-btn .fs-exit) {
  display: block;
}
.markdown-body :deep(blockquote) {
  margin: 8px 0;
  padding: 2px 12px;
  border-left: 3px solid var(--line);
  color: var(--text-2);
}
.markdown-body :deep(table) {
  border-collapse: collapse;
  margin: 8px 0;
  display: block;
  overflow-x: auto;
}
.markdown-body :deep(th),
.markdown-body :deep(td) {
  border: 1px solid var(--line);
  padding: 4px 10px;
}
.markdown-body :deep(a) {
  color: var(--brand);
}
.markdown-body :deep(hr) {
  border: none;
  border-top: 1px solid var(--line);
  margin: 12px 0;
}
.user .bubble {
  background: var(--user-bubble);
  color: var(--user-bubble-text);
}
.assistant .bubble {
  background: var(--assistant-bubble);
  color: var(--text-1);
}
.cursor {
  color: #409eff;
  animation: blink 1s steps(1) infinite;
}
/* 流式 Markdown 的光标跟随最后一段内容，避免额外占一行。 */
.streaming-bubble :deep(.markdown-body > :last-child::after) {
  content: '▍';
  color: #409eff;
  margin-left: 2px;
  animation: blink 1s steps(1) infinite;
}
@keyframes blink {
  50% {
    opacity: 0;
  }
}
.result-cards {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-top: 12px;
  width: 100%;
}
.artifact-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--bg-card);
  box-shadow: 0 1px 2px rgba(15, 23, 42, 0.04);
}
.artifact-icon {
  width: 38px;
  height: 38px;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #fef2f2;
  color: #d93025;
  font-size: 20px;
  flex-shrink: 0;
}
.artifact-info {
  flex: 1;
  min-width: 0;
}
.artifact-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-1);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.artifact-type {
  margin-top: 2px;
  font-size: 12px;
  color: var(--text-3);
}
.artifact-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}
.edit-summary {
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--bg-card);
  overflow: hidden;
}
.edit-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  border-bottom: 1px solid var(--line-soft);
}
.edit-head-left {
  display: flex;
  align-items: baseline;
  gap: 12px;
  min-width: 0;
}
.edit-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-1);
}
.edit-total {
  display: inline-flex;
  gap: 6px;
  font-size: 12px;
}
.edit-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 9px 14px;
  cursor: pointer;
}
.edit-row:hover {
  background: var(--bg-hover);
}
.edit-row + .edit-row {
  border-top: 1px solid var(--line-soft);
}
.edit-path {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-family: Consolas, Monaco, 'Courier New', monospace;
  font-size: 12.5px;
  color: var(--text-2);
}
.edit-stat {
  flex-shrink: 0;
  font-size: 12px;
}
.edit-stat .add,
.edit-total .add {
  color: #2da44e;
  font-style: normal;
}
.edit-stat .del,
.edit-total .del {
  color: #cf222e;
  font-style: normal;
}
/* ---------- 过程日志：极简单行，对齐 WorkBuddy ---------- */
.live-log {
  display: flex;
  flex-direction: column;
  gap: 1px;
  width: 100%;
  margin: 0 0 10px;
  flex: 0 0 auto;
}
.live-row {
  display: grid;
  grid-template-columns: 20px minmax(0, 1fr);
  align-items: start;
  flex: 0 0 auto;
}
/* 左侧图标轨道：颜色随状态变化，图标本身即视觉锚点（不再画竖线） */
.live-rail {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 22px;
  color: var(--text-3);
}
.live-row.running .live-rail {
  color: var(--brand);
  animation: live-icon-pulse 1.6s ease-in-out infinite;
}
.live-row.error .live-rail {
  color: #cf222e;
}
@keyframes live-icon-pulse {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.45; }
}
.live-main {
  display: grid;
  grid-template-columns: 126px minmax(0, 1fr) auto auto;
  align-items: center;
  column-gap: 12px;
  min-width: 0;
  min-height: 28px;
  padding: 2px 6px;
  border-radius: 4px;
  font-size: 12.5px;
  line-height: 1.55;
  color: var(--text-2);
}
.live-main.clickable {
  cursor: pointer;
  user-select: none;
}
.live-main.clickable:hover {
  background: var(--bg-hover);
  color: var(--text-1);
}
.live-row.running .live-title {
  color: var(--brand);
}
.live-row.error .live-title {
  color: #cf222e;
}
.live-title {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-weight: 500;
}
.live-note {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--text-3);
  font-family: Consolas, Monaco, 'Courier New', monospace;
  font-size: 12px;
}
.live-flag {
  flex-shrink: 0;
  padding: 0 4px;
  border-radius: 3px;
  background: rgba(207, 34, 46, 0.09);
  color: #cf222e;
  font-size: 11px;
}
/* 箭头紧跟内容，hover 才显现，避免每行右侧挂一排箭头显得杂乱 */
.live-chevron {
  flex-shrink: 0;
  margin-left: 2px;
  color: var(--text-3);
  font-size: 11px;
  opacity: 0;
  transition: transform 0.18s ease, opacity 0.15s ease;
}
.live-main:hover .live-chevron,
.live-chevron.expanded {
  opacity: 1;
}
.live-chevron.expanded {
  transform: rotate(180deg);
}
.live-detail {
  grid-column: 2;
  margin: 2px 0 6px;
  padding: 8px 10px;
  border-radius: 6px;
  background: var(--bg-card-muted);
  color: var(--text-2);
  font-family: Consolas, Monaco, 'Courier New', monospace;
  font-size: 11.5px;
  line-height: 1.55;
  white-space: pre-wrap;
  word-break: break-word;
  max-height: 240px;
  overflow-y: auto;
}
/* 「已完成」展开后的过程区：思考 + 过程日志 */
.process-panel {
  display: flex;
  flex-direction: column;
  /* 不参与 msg-stack 的 flex 收缩，否则思考块会把后面的日志挤成 0 高 */
  flex: 0 0 auto;
  width: 100%;
  margin: 0 0 10px;
}
.process-panel > * {
  flex: 0 0 auto;
}
.process-timeline-panel {
  padding: 2px 4px 2px 2px;
}
.process-section-label {
  display: flex;
  align-items: center;
  gap: 7px;
  margin: 0 0 10px;
  color: var(--text-3);
  font-size: 12px;
  font-weight: 500;
}
.process-live-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--brand);
  animation: live-thinking-pulse 1.4s ease-in-out infinite;
}
.live-timeline-panel {
  width: 100%;
  margin: 0 0 10px;
  padding: 2px 4px 2px 2px;
  flex: 0 0 auto;
}
@keyframes live-thinking-pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.35;
  }
}
/* 展开后只由外层 .chat-body 统一滚动，避免嵌套滚动条 */
/* 二级折叠：思考正文再点一次才展开 */
.thinking-fold {
  margin: 0 0 10px;
  flex: 0 0 auto;
}
.thinking-fold-head {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin: 0;
  padding: 2px 6px 2px 2px;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: var(--text-2);
  font-size: 12.5px;
  font-weight: 500;
  cursor: pointer;
}
.thinking-fold-head:hover {
  background: var(--bg-hover);
  color: var(--text-1);
}
.fold-chevron {
  font-size: 11px;
  color: var(--text-3);
  transition: transform 0.18s ease;
}
.fold-chevron.expanded {
  transform: rotate(90deg);
}
.fold-hint {
  color: var(--text-3);
  font-size: 11.5px;
  font-weight: 400;
}
.thinking-fold .thinking-text {
  margin-top: 6px;
  padding: 10px 12px;
  border-left: 2px solid var(--line);
  border-radius: 0 6px 6px 0;
  background: var(--bg-card-muted);
  color: var(--text-2);
  max-height: none;
  overflow-y: visible;
}
/* 流式头部：脉动指示 + 计时 */
.streaming-meta {
  gap: 6px;
}
.meta-spinner {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #0969da;
  animation: meta-spinner-pulse 1.4s ease-out infinite;
}
@keyframes meta-spinner-pulse {
  0% { box-shadow: 0 0 0 0 rgba(9, 105, 218, 0.3); }
  70% { box-shadow: 0 0 0 6px rgba(9, 105, 218, 0); }
  100% { box-shadow: 0 0 0 0 rgba(9, 105, 218, 0); }
}
.cancel-blocker {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 6px 0 10px;
  padding: 8px 10px;
  border: 1px solid #f2d49b;
  border-radius: 8px;
  background: #fff9ec;
  color: #8a5a00;
  font-size: 12px;
}
.cancel-blocker span {
  flex: 1;
  min-width: 0;
}
/* 过程日志里的滚动条做成细窄样式 */
.live-detail::-webkit-scrollbar {
  width: 6px;
}
.live-detail::-webkit-scrollbar-thumb {
  border-radius: 3px;
  background: rgba(31, 35, 41, 0.16);
}
.chat-input {
  margin-top: 12px;
  border-top: 1px solid var(--line-soft);
  padding-top: 12px;
  transition: background 0.18s ease, box-shadow 0.18s ease;
}
.chat-input.is-dragging {
  background: var(--brand-tint);
  box-shadow: 0 0 0 2px var(--brand-light) inset;
  border-radius: 10px;
}
.composer-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.voice-input-button.is-listening {
  border-color: var(--brand);
  background: var(--brand-tint);
  color: var(--brand);
  animation: voice-input-pulse 1.4s ease-in-out infinite;
}
.voice-input-indicator {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-right: auto;
  color: var(--brand);
  font-size: 12px;
  font-weight: 500;
}
.voice-input-indicator i {
  display: block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--brand);
  animation: voice-input-dot 1.1s ease-in-out infinite;
}
.voice-input-indicator.is-error {
  color: var(--el-color-danger, #f56c6c);
}
.voice-input-indicator.is-error i {
  background: currentColor;
  animation: none;
}
@keyframes voice-input-pulse {
  0%,
  100% {
    box-shadow: 0 0 0 0 color-mix(in srgb, var(--brand) 35%, transparent);
  }
  50% {
    box-shadow: 0 0 0 4px color-mix(in srgb, var(--brand) 16%, transparent);
  }
}
@keyframes voice-input-dot {
  0%,
  100% {
    opacity: 0.45;
    transform: scale(0.85);
  }
  50% {
    opacity: 1;
    transform: scale(1.15);
  }
}
@media (prefers-reduced-motion: reduce) {
  .voice-input-button.is-listening,
  .voice-input-indicator i {
    animation: none;
  }
}
.ws-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--text-2);
  background: var(--bg-card-muted);
  border-radius: 6px;
  padding: 3px 8px;
  max-width: 55%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.sandbox-chip {
  display: inline-flex;
  align-items: center;
  font-size: 12px;
  color: var(--text-2);
  background: var(--bg-card-muted);
  border-radius: 6px;
  padding: 3px 8px;
  white-space: nowrap;
}
.sandbox-chip.enabled {
  color: var(--brand);
  background: var(--brand-tint);
}
.kb-chip {
  color: var(--brand);
  background: var(--brand-tint);
  max-width: 260px;
}

.knowledge-parent {
  position: relative;
}

.knowledge-parent-content {
  min-width: 0;
}

.agent-parent-content {
  min-width: 0;
}

.attach-parent-content {
  min-width: 0;
}

.plus-menu-item {
  display: flex;
  width: 100%;
  min-width: 0;
  align-items: center;
  gap: 10px;
  line-height: 1;
}

.plus-menu-icon {
  width: 18px;
  flex: none;
  color: var(--text-2);
  font-size: 16px;
  transition: color 150ms ease;
}

.plus-menu-label {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  color: inherit;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.plus-menu-arrow {
  flex: none;
  margin-left: auto;
  color: var(--text-3);
  font-size: 12px;
}

:global(.composer-plus-popper.el-popper) {
  padding: 6px;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--bg-card);
  box-shadow:
    0 10px 26px rgba(30, 38, 35, 0.12),
    0 2px 7px rgba(30, 38, 35, 0.06);
}

:global(.composer-plus-popper .el-popper__arrow) {
  display: none;
}

:global(.composer-plus-popper .el-dropdown-menu) {
  min-width: 228px;
  padding: 0;
  border: 0;
  background: transparent;
}

:global(.composer-plus-popper .el-dropdown-menu__item) {
  min-width: 228px;
  height: 35px;
  margin: 0;
  padding: 0 10px;
  border-radius: 9px;
  color: var(--text-1);
  font-size: 13px;
  line-height: 35px;
  transition:
    background-color 150ms ease,
    color 150ms ease;
}

:global(.composer-plus-popper .el-dropdown-menu__item:not(.is-disabled):hover) {
  background: var(--bg-hover);
  color: var(--text-1);
}

:global(.composer-plus-popper .el-dropdown-menu__item:not(.is-disabled):focus) {
  background: var(--bg-hover);
  color: var(--text-1);
}

:global(.composer-plus-popper .el-dropdown-menu__item--divided) {
  margin-top: 5px;
  border-top: 1px solid var(--line-soft);
}

:global(.composer-plus-popper .el-dropdown-menu__item--divided::before) {
  display: none;
}

:global(.composer-plus-popper .el-dropdown-menu__item.is-disabled) {
  color: var(--text-3);
}

:global(.attach-submenu-popper.el-popper) {
  padding: 6px;
  border: 1px solid var(--line);
  border-radius: 12px;
  background: var(--bg-card);
  box-shadow:
    0 10px 26px rgba(30, 38, 35, 0.12),
    0 2px 7px rgba(30, 38, 35, 0.06);
}

:global(.attach-submenu-popper .el-popper__arrow) {
  display: none;
}

.attach-submenu-list {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.attach-submenu-item {
  display: flex;
  width: 100%;
  align-items: center;
  gap: 9px;
  padding: 8px 10px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--text-1);
  font: inherit;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
  transition:
    background-color 150ms ease,
    color 150ms ease;
}

.attach-submenu-item .el-icon {
  color: var(--text-2);
  font-size: 15px;
}

.attach-submenu-item:hover:not(:disabled),
.attach-submenu-item:focus-visible {
  outline: none;
  background: var(--bg-hover);
}

.attach-submenu-item:hover:not(:disabled) .el-icon {
  color: var(--brand);
}

.attach-submenu-item:disabled {
  color: var(--text-3);
  cursor: not-allowed;
  opacity: 0.62;
}

.knowledge-submenu-list {
  display: flex;
  max-height: 96px;
  flex-direction: column;
  gap: 2px;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: rgba(31, 35, 41, 0.22) transparent;
}

.knowledge-submenu-list::-webkit-scrollbar {
  width: 6px;
}

.knowledge-submenu-list::-webkit-scrollbar-track {
  background: transparent;
}

.knowledge-submenu-list::-webkit-scrollbar-thumb {
  border-radius: 3px;
  background: rgba(31, 35, 41, 0.22);
}

.knowledge-submenu-item {
  display: flex;
  width: 100%;
  align-items: center;
  gap: 8px;
  padding: 5px 8px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--text-2);
  font: inherit;
  font-size: 12.5px;
  text-align: left;
  cursor: pointer;
}

.knowledge-submenu-item:hover,
.knowledge-submenu-item.selected {
  background: var(--brand-tint);
  color: var(--brand);
}

.agent-submenu-list {
  display: flex;
  max-height: 210px;
  flex-direction: column;
  gap: 2px;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: rgba(31, 35, 41, 0.22) transparent;
}

.agent-submenu-list::-webkit-scrollbar {
  width: 6px;
}

.agent-submenu-list::-webkit-scrollbar-track {
  background: transparent;
}

.agent-submenu-list::-webkit-scrollbar-thumb {
  border-radius: 3px;
  background: rgba(31, 35, 41, 0.22);
}

.agent-submenu-name {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  text-align: left;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.knowledge-submenu-name {
  min-width: 0;
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.knowledge-check {
  flex: none;
  font-weight: 700;
}
.flag-chip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: #b88230;
  background: #fdf6ec;
  border-radius: 6px;
  padding: 3px 8px;
  max-width: 40%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.flag-chip.clickable {
  cursor: pointer;
}
.flag-chip.clickable:hover {
  background: #fbeccd;
}
.composer-right {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.perm-icon {
  color: #e6a23c;
}
.perm-select {
  width: 140px;
}
.mention-list {
  max-height: 200px;
  overflow-y: auto;
  border: 1px solid var(--line);
  border-radius: 6px;
  margin-bottom: 8px;
}
.mention-item {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 6px 10px;
  font-size: 12.5px;
  color: var(--text-1);
  cursor: pointer;
}
.mention-item:hover,
.mention-item.active {
  background: var(--brand-tint);
}
.mention-rel {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.msg-image {
  display: block;
  max-width: 220px;
  border-radius: 6px;
  margin-bottom: 6px;
}
.msg-attachments {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 8px;
}
.msg-attachment {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  max-width: 240px;
  padding: 5px 8px 5px 5px;
  border: 1px solid var(--line);
  border-radius: 8px;
  background: var(--bg-card-muted);
}
.msg-attachment-thumb {
  width: 32px;
  height: 32px;
  object-fit: cover;
  border-radius: 5px;
}
.msg-attachment-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: 5px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 9px;
  font-weight: 700;
  letter-spacing: 0.02em;
}
.msg-attachment-name {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--text-2);
  font-size: 12px;
}
.pending-files {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 8px;
}
.pending-file {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 190px;
  max-width: 280px;
  padding: 6px;
  border: 1px solid var(--line);
  border-radius: 9px;
  background: var(--bg-card-muted);
}
.pending-file-thumb {
  width: 38px;
  height: 38px;
  flex: none;
  object-fit: cover;
  border-radius: 6px;
}
.pending-file-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  flex: none;
  border-radius: 6px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 9px;
  font-weight: 700;
}
.pending-file-info {
  display: flex;
  flex: 1;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
}
.pending-file-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--text-1);
  font-size: 12.5px;
}
.pending-file-size {
  color: var(--text-3);
  font-size: 10.5px;
}
.pending-file-remove {
  width: 22px;
  height: 22px;
  flex: none;
  border: 0;
  border-radius: 50%;
  background: transparent;
  color: var(--text-3);
  font-size: 17px;
  line-height: 20px;
  cursor: pointer;
}
.pending-file-remove:hover {
  background: var(--bg-hover);
  color: #d44c4c;
}
.attachment-input {
  display: none;
}
.pending-image {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.pending-thumb {
  height: 72px;
  border: 1px solid var(--line);
  border-radius: 6px;
}
.pending-interactions {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.pending-interaction {
  padding: 12px;
  border: 1px solid var(--line);
  border-radius: 10px;
  background: var(--bg-card);
}
.pending-interaction-head {
  display: flex;
  justify-content: space-between;
  gap: 10px;
  font-size: 13px;
}
.pending-interaction-head span {
  color: var(--text-3);
  font-family: var(--hg-mono);
  font-size: 10px;
}
.pending-interaction-call {
  max-height: 150px;
  overflow: auto;
  margin: 10px 0;
  padding: 8px;
  border-radius: 7px;
  background: var(--bg-page);
  white-space: pre-wrap;
  word-break: break-all;
  font-size: 11px;
}
.pending-interaction-actions,
.pending-tool-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
}
.pending-tool-response {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.pending-empty {
  padding: 24px;
  color: var(--text-3);
  text-align: center;
}
.chat-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 8px;
}
</style>
