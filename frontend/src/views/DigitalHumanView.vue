<template>
  <div class="hg-view digital-human-view">
    <header class="page-head">
      <div>
        <h1>数字人管理</h1>
        <p>管理数字人形象、声音与扩展参数，配置保存后可在对话朗读中直接使用</p>
      </div>
      <div class="head-status">
        <el-tag :type="runtimeStatus.available ? 'success' : 'danger'" effect="light">
          {{ runtimeStatus.available ? 'OpenTalking 已连接' : 'OpenTalking 未连接' }}
        </el-tag>
        <span class="runtime-address">{{ runtimeStatus.baseUrl || '未配置服务地址' }}</span>
        <el-button :loading="refreshing" @click="refreshAll">刷新</el-button>
      </div>
    </header>

    <el-alert
      v-if="!runtimeStatus.available"
      class="service-alert"
      type="warning"
      :closable="false"
      show-icon
      title="本地 OpenTalking 服务暂未连接"
      :description="serviceAlertText"
    />

    <section class="section-card">
      <div class="section-head">
        <div>
          <h2>数字人配置</h2>
          <p>可创建多个数字人配置，分别绑定不同形象与声音；“当前默认”配置会用于对话朗读。</p>
        </div>
        <el-button v-if="canAdd" type="primary" @click="openCreateProfile">新增数字人配置</el-button>
      </div>

      <el-table v-loading="profilesLoading" :data="profiles" class="profile-table" empty-text="暂无数字人配置">
        <el-table-column label="配置名称" min-width="180">
          <template #default="{ row }">
            <div class="profile-name-cell">
              <div class="profile-name-line">
                <strong>{{ row.name }}</strong>
                <el-tag v-if="row.defaultProfile" type="success" size="small" effect="light">当前默认</el-tag>
              </div>
              <span>{{ row.description || '暂无描述' }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="数字人形象" min-width="165">
          <template #default="{ row }">
            <div class="avatar-cell">
              <img v-if="avatarThumbnails[row.avatarId]" :src="avatarThumbnails[row.avatarId]" alt="" />
              <span v-else class="avatar-mini-placeholder">人</span>
              <div>
                <strong>{{ avatarName(row.avatarId) }}</strong>
                <code>{{ row.avatarId }}</code>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="声音定制" min-width="170">
          <template #default="{ row }">
            <div class="voice-cell">
              <strong>{{ row.voiceName || row.voiceId }}</strong>
              <span>{{ row.voiceId }}</span>
              <small>{{ row.ttsProvider }} · OpenTalking 合成</small>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="引擎 / 模型" min-width="105">
          <template #default="{ row }">
            <div class="engine-cell">
              <el-tag size="small" effect="plain">{{ row.ttsProvider }}</el-tag>
              <span>{{ row.modelType }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="70" align="center">
          <template #default="{ row }">
            <el-tag :type="row.enabled ? 'success' : 'info'" size="small">
              {{ row.enabled ? '启用' : '停用' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <div class="row-actions">
              <el-button v-if="canEdit" link type="primary" @click="openEditProfile(row)">编辑</el-button>
              <el-button
                v-if="canDefault && !row.defaultProfile && row.enabled"
                link
                type="success"
                @click="setDefaultProfile(row)"
              >
                设为默认
              </el-button>
              <el-button
                v-if="canRemove"
                link
                type="danger"
                :disabled="!!row.defaultProfile && profiles.length === 1"
                @click="removeProfile(row)"
              >
                删除
              </el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>
    </section>

    <section class="section-card">
      <div class="section-head">
        <div>
          <h2>我的数字人形象</h2>
          <p>形象来自本地 OpenTalking 资产库，可上传正面人物视频生成自己的数字人。</p>
        </div>
        <div class="section-actions">
          <el-button :loading="avatarsLoading" @click="refreshAvatars">刷新形象</el-button>
          <el-button v-if="canAvatarAdd" type="primary" @click="openAvatarDialog">定制数字人</el-button>
        </div>
      </div>

      <div v-if="avatarsLoading && !avatars.length" class="avatar-loading">正在读取形象资产…</div>
      <div v-else-if="avatars.length" class="avatar-grid">
        <article v-for="avatar in avatars" :key="avatar.avatarId" class="avatar-card">
          <div class="avatar-cover">
            <img v-if="avatarThumbnails[avatar.avatarId]" :src="avatarThumbnails[avatar.avatarId]" :alt="avatar.name" />
            <div v-else class="avatar-cover-empty">
              <span>{{ (avatar.name || avatar.avatarId).slice(0, 1) }}</span>
            </div>
            <el-tag class="avatar-status" :type="avatarStatusType(avatar.status)" size="small">
              {{ avatarStatusLabel(avatar.status) }}
            </el-tag>
          </div>
          <div class="avatar-card-body">
            <strong>{{ avatar.name || avatar.avatarId }}</strong>
            <code>{{ avatar.avatarId }}</code>
            <p>{{ avatar.description || '暂无描述' }}</p>
            <div class="avatar-card-foot">
              <span class="model-pill">{{ avatar.modelType || 'wav2lip' }}</span>
              <div class="row-actions">
                <el-button v-if="canAvatarEdit" link type="primary" @click="openEditAvatar(avatar)">人物模式</el-button>
                <el-button
                  v-if="canAvatarRemove && avatar.custom"
                  link
                  type="danger"
                  :disabled="profileUsesAvatar(avatar.avatarId)"
                  :title="profileUsesAvatar(avatar.avatarId) ? '该形象正在被数字人配置使用' : ''"
                  @click="removeAvatar(avatar)"
                >
                  删除
                </el-button>
              </div>
            </div>
          </div>
        </article>
      </div>
      <el-empty v-else description="暂无可用的数字人形象，请先启动 OpenTalking 或定制一个形象" :image-size="76" />
    </section>

    <el-dialog
      v-model="profileDialogVisible"
      :title="editingProfileId ? '编辑数字人配置' : '新增数字人配置'"
      width="780px"
      destroy-on-close
      class="digital-human-dialog"
    >
      <el-form label-position="top" class="digital-human-form">
        <div class="form-grid two">
          <el-form-item label="配置名称" required>
            <el-input v-model="profileForm.name" maxlength="100" placeholder="如：肥鱼数字人" />
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number v-model="profileForm.sortOrder" :min="0" :max="9999" controls-position="right" />
          </el-form-item>
        </div>

        <el-form-item label="描述">
          <el-input v-model="profileForm.description" type="textarea" :rows="2" maxlength="500" placeholder="描述这个数字人的用途和风格" />
        </el-form-item>

        <div class="form-grid two">
          <el-form-item label="数字人形象" required>
            <el-select v-model="profileForm.avatarId" filterable allow-create default-first-option style="width: 100%" placeholder="选择或输入形象标识">
              <el-option
                v-for="avatar in avatarOptions"
                :key="avatar.avatarId"
                :label="`${avatar.name || avatar.avatarId}（${avatar.avatarId}）`"
                :value="avatar.avatarId"
              />
            </el-select>
            <div class="field-hint">默认形象：{{ runtimeStatus.defaultAvatarId || 'companion' }}；可在下方定制并上传新形象。</div>
            <el-alert
              v-if="!profileAvatarSupported"
              type="warning"
              :closable="false"
              show-icon
              title="当前形象只有静态图片，QuickTalk 需要带视频模板的形象；请选择带视频预览的形象，或先上传人物视频定制数字人"
            />
          </el-form-item>
          <el-form-item label="算法模型">
            <el-select v-model="profileForm.modelType" style="width: 100%">
              <el-option v-for="item in modelOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
            <div class="field-hint">仅列出当前 OpenTalking 已连接模型；模型由 OpenTalking 的 local/OmniRT 后端提供。</div>
          </el-form-item>
        </div>

        <div class="voice-panel">
          <div class="voice-panel-head">
            <div>
              <strong>声音定制</strong>
              <span>当前 TTS 引擎：{{ voiceCatalog?.engine || profileForm.ttsProvider }}</span>
            </div>
            <div class="voice-panel-actions">
              <el-tag size="small" effect="plain">{{ profileForm.voiceName || profileForm.voiceId || '未选择音色' }}</el-tag>
              <el-button v-if="canCloneVoice" size="small" plain @click="openCloneVoice">克隆音色</el-button>
            </div>
          </div>

          <div class="form-grid two">
            <el-form-item label="预设音色">
              <el-select
                v-model="profileForm.voiceId"
                filterable
                allow-create
                default-first-option
                style="width: 100%"
                placeholder="选择预设或输入自定义音色 ID"
                @change="onVoicePresetChange"
              >
                <el-option v-for="voice in providerVoices" :key="`${voice.provider || voice.locale}:${voice.id}`" :label="`${voice.name} · ${voice.gender} · ${voice.locale}`" :value="voice.id">
                  <div class="voice-option">
                    <strong>{{ voice.name }}</strong>
                    <span>{{ voice.gender }} · {{ voice.locale }} · {{ voice.description }}</span>
                  </div>
                </el-option>
              </el-select>
            </el-form-item>
            <el-form-item label="音色 ID">
              <el-input v-model="profileForm.voiceId" maxlength="128" placeholder="如：zh-CN-XiaoxiaoNeural" @change="onVoicePresetChange" />
              <div class="field-hint">选择 OpenTalking 返回的预设或克隆音色，也可填写当前 TTS provider 支持的自定义音色 ID。</div>
            </el-form-item>
          </div>

          <div v-if="voiceCatalog?.supportsRate || voiceCatalog?.supportsPitch || voiceCatalog?.supportsVolume" class="form-grid three">
            <el-form-item :label="`语速 ${signed(profileForm.voiceRate)}%`">
              <el-slider v-model="profileForm.voiceRate" :min="-50" :max="100" :step="5" show-input :show-input-controls="false" />
            </el-form-item>
            <el-form-item :label="`音调 ${signed(profileForm.voicePitch)}Hz`">
              <el-slider v-model="profileForm.voicePitch" :min="-50" :max="50" :step="2" show-input :show-input-controls="false" />
            </el-form-item>
            <el-form-item :label="`音量 ${signed(profileForm.voiceVolume)}%`">
              <el-slider v-model="profileForm.voiceVolume" :min="-50" :max="50" :step="5" show-input :show-input-controls="false" />
            </el-form-item>
          </div>

          <div class="preview-row">
            <el-input v-model="previewText" maxlength="120" placeholder="输入试听文本" />
            <el-button
              v-if="canPreviewVoice"
              type="primary"
              plain
              :loading="previewing"
              :disabled="!voiceCatalog?.supportsPreview"
              @click="playVoicePreview"
            >
              {{ previewing ? '合成中…' : '试听音色' }}
            </el-button>
            <audio v-if="previewUrl" ref="previewAudioRef" :src="previewUrl" controls class="preview-audio" />
          </div>
          <div v-if="voiceCatalog && !voiceCatalog.supportsPreview" class="field-hint">
            当前 OpenTalking 尚未连接或 TTS 引擎不支持在线试听，仍可保存音色配置。
          </div>
        </div>

        <div class="form-grid two">
          <el-form-item label="TTS 引擎">
            <el-select v-model="profileForm.ttsProvider" style="width: 100%" @change="onTtsProviderChange">
              <el-option v-for="provider in ttsProviderOptions" :key="provider" :label="TTS_PROVIDER_LABELS[provider] || provider" :value="provider" />
            </el-select>
            <div class="field-hint">实际可用 provider 由 OpenTalking `/health` 返回；云端/本地引擎需在 OpenTalking 中完成配置。</div>
          </el-form-item>
          <el-form-item label="状态">
            <div class="switch-row">
              <el-switch v-model="profileForm.enabled" active-text="启用" inactive-text="停用" />
              <span>只有启用的默认配置会用于新的对话朗读。</span>
            </div>
          </el-form-item>
        </div>

        <el-form-item label="扩展配置（JSON，可选）">
          <el-input v-model="profileForm.extraConfig" type="textarea" :rows="3" placeholder='例如：{"tts_model":"qwen3-tts-flash-realtime","stt_provider":"sensevoice"}' />
          <div class="field-hint">可配置 OpenTalking 的 tts_model、stt_provider、wav2lip_postprocess_mode；语音识别与智能体执行仍由 HarnessAgent 负责。</div>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="profileDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingProfile" @click="saveProfile">保存配置</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="avatarDialogVisible" title="定制我的数字人" width="620px" destroy-on-close>
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="上传一段正面人物口播视频"
        description="OpenTalking 会以现有资产为底模创建自定义形象；建议 5-30 秒、面部清晰、头部稳定、光线均匀。"
      />
      <el-form label-position="top" class="avatar-form">
        <div class="form-grid two">
          <el-form-item label="形象名称" required>
            <el-input v-model="avatarForm.name" maxlength="100" placeholder="如：我的数字人" />
          </el-form-item>
          <el-form-item label="基础形象">
            <el-select v-model="avatarForm.baseAvatarId" filterable style="width: 100%">
              <el-option
                v-for="avatar in avatarBaseOptions"
                :key="avatar.avatarId"
                :label="`${avatar.name || avatar.avatarId}（${avatar.avatarId}）`"
                :value="avatar.avatarId"
              />
            </el-select>
          </el-form-item>
        </div>
        <div class="form-grid two">
          <el-form-item label="目标模型">
            <el-select v-model="avatarForm.modelType" style="width: 100%">
              <el-option v-for="item in modelOptions" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </el-form-item>
          <el-form-item label="人物模式">
            <el-select v-model="avatarForm.personMode" style="width: 100%">
              <el-option label="单人" value="single" />
              <el-option label="双人" value="double" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item>
          <el-checkbox v-model="avatarForm.removeBackground">移除参考视频背景（需要 OpenTalking 已安装抠图模型）</el-checkbox>
        </el-form-item>
        <el-form-item label="人物视频" required>
          <label class="video-picker" :class="{ selected: !!avatarForm.videoFile }">
            <input type="file" accept="video/mp4,video/quicktime,video/x-msvideo,video/webm,video/x-matroska" @change="onVideoPicked" />
            <strong>{{ avatarForm.videoFile ? avatarForm.videoFile.name : '点击选择视频文件' }}</strong>
            <span>{{ avatarForm.videoFile ? `${formatFileSize(avatarForm.videoFile.size)} · 点击可重新选择` : '支持 MP4、MOV、AVI、MKV、WebM，最大 50MB' }}</span>
          </label>
        </el-form-item>
        <div v-if="avatarCreatedId" class="task-box">
          <div class="task-box-head">
            <strong>{{ avatarCreatedId }}</strong>
            <span>生成完成</span>
          </div>
          <p class="task-hint">新形象已写入 OpenTalking 资产库，可在数字人配置中选择。</p>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="avatarDialogVisible = false">关闭</el-button>
        <el-button type="primary" :loading="creatingAvatar" @click="submitAvatar">
          开始生成
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="avatarEditDialogVisible" title="编辑形象人物模式" width="460px" destroy-on-close>
      <el-form label-position="top">
        <el-form-item label="人物模式">
          <el-select v-model="avatarEditForm.personMode" style="width: 100%">
            <el-option label="单人" value="single" />
            <el-option label="双人" value="double" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="avatarEditDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingAvatar" @click="saveAvatarEdit">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="cloneDialogVisible" title="克隆我的音色" width="620px" destroy-on-close>
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="OpenTalking 声音克隆"
        description="上传 5-30 秒清晰、单人、无背景音乐的朗读音频。克隆由 OpenTalking 的本地 CosyVoice / IndexTTS / F5-TTS 或已配置的云端 TTS 完成。"
      />
      <el-form label-position="top" class="avatar-form">
        <div class="form-grid two">
          <el-form-item label="音色名称" required>
            <el-input v-model="cloneForm.displayLabel" maxlength="100" placeholder="如：我的播音音色" />
          </el-form-item>
          <el-form-item label="克隆引擎" required>
            <el-select v-model="cloneForm.provider" style="width: 100%" @change="applyCloneModelDefault">
              <el-option label="本地 CosyVoice" value="local_cosyvoice" />
              <el-option label="IndexTTS" value="indextts" />
              <el-option label="本地 F5-TTS" value="local_f5_tts" />
              <el-option label="DashScope CosyVoice" value="dashscope" />
              <el-option label="阿里云 CosyVoice" value="cosyvoice" />
              <el-option label="小米 MiMo" value="xiaomi_mimo" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="目标模型 ID" required>
          <el-input v-model="cloneForm.targetModel" maxlength="160" placeholder="填写 OpenTalking 已启用的克隆模型 ID" />
        </el-form-item>
        <el-form-item label="参考音频" required>
          <label class="video-picker" :class="{ selected: !!cloneForm.audioFile }">
            <input type="file" accept="audio/wav,audio/x-wav,audio/mpeg,audio/mp4,audio/webm" @change="onCloneAudioPicked" />
            <strong>{{ cloneForm.audioFile ? cloneForm.audioFile.name : '点击选择参考音频' }}</strong>
            <span>{{ cloneForm.audioFile ? `${formatFileSize(cloneForm.audioFile.size)} · 点击可重新选择` : '支持 WAV、MP3、M4A、WebM，最大 12MB' }}</span>
          </label>
        </el-form-item>
        <el-form-item label="参考文本（可选）">
          <el-input v-model="cloneForm.promptText" type="textarea" :rows="2" maxlength="500" placeholder="填写音频中朗读的文字，可提升部分本地克隆引擎的相似度" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="cloneDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="cloningVoice" @click="submitVoiceClone">开始克隆</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  cloneDigitalHumanVoice,
  createDigitalHumanAvatar,
  createDigitalHumanProfile,
  deleteDigitalHumanAvatar,
  deleteDigitalHumanProfile,
  getDigitalHumanAvatarThumbnail,
  getDigitalHumanRuntimeStatus,
  getDigitalHumanVoices,
  listDigitalHumanAvatars,
  listDigitalHumanProfiles,
  previewDigitalHumanVoice,
  setDefaultDigitalHumanProfile,
  updateDigitalHumanAvatar,
  updateDigitalHumanProfile,
  type DigitalHumanAvatar,
  type DigitalHumanProfile,
  type DigitalHumanProfileInput,
  type DigitalHumanRuntimeStatus,
  type DigitalHumanVoiceCatalog,
} from '@/api/digitalHumanAdmin'
import { extractErrorMessage } from '@/api/request'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const refreshing = ref(false)
const profilesLoading = ref(false)
const avatarsLoading = ref(false)
const profiles = ref<DigitalHumanProfile[]>([])
const avatars = ref<DigitalHumanAvatar[]>([])
const avatarThumbnails = reactive<Record<string, string>>({})
let thumbnailGeneration = 0
const voiceCatalog = ref<DigitalHumanVoiceCatalog | null>(null)
const runtimeStatus = reactive<DigitalHumanRuntimeStatus>({
  available: false,
  baseUrl: '',
  message: '正在检查 OpenTalking 服务状态…',
  engine: '',
  model: '',
  defaultAvatarId: 'companion',
  activeSessions: 0,
  models: [],
  ttsProviders: [],
})

const canAdd = computed(() => auth.hasPermi('system:digital-human:add'))
const canEdit = computed(() => auth.hasPermi('system:digital-human:edit'))
const canRemove = computed(() => auth.hasPermi('system:digital-human:remove'))
const canDefault = computed(() => auth.hasPermi('system:digital-human:default'))
const canAvatarAdd = computed(() => auth.hasPermi('system:digital-human:avatar:add'))
const canAvatarEdit = computed(() => auth.hasPermi('system:digital-human:avatar:edit'))
const canAvatarRemove = computed(() => auth.hasPermi('system:digital-human:avatar:remove'))
const canPreviewVoice = computed(() => auth.hasPermi('system:digital-human:voice:preview'))
const canCloneVoice = computed(() => auth.hasPermi('system:digital-human:voice:clone'))

const serviceAlertText = computed(() => {
  if (!runtimeStatus.message) return '请启动本地 OpenTalking Docker 服务后刷新页面：services\\opentalking\\start-local.ps1'
  return `${runtimeStatus.message}。本地启动脚本：services\\opentalking\\start-local.ps1`
})

const MODEL_LABELS: Record<string, string> = {
  quicktalk: 'QuickTalk（OpenTalking 推荐）',
  wav2lip: 'Wav2Lip',
  musetalk: 'MuseTalk',
  flashtalk: 'FlashTalk',
  flashhead: 'FlashHead',
  fasterliveportrait: 'FasterLivePortrait',
  mock: 'Mock（联调模式）',
}
const TTS_PROVIDER_LABELS: Record<string, string> = {
  edge: 'Edge TTS（默认，免密钥）',
  openai_compatible: 'OpenAI Compatible TTS',
  dashscope: 'DashScope / Qwen TTS',
  local_cosyvoice: '本地 CosyVoice',
  indextts: 'IndexTTS（本地 / OmniRT）',
  local_f5_tts: '本地 F5-TTS',
  cosyvoice: '阿里云 CosyVoice',
  xiaomi_mimo: '小米 MiMo TTS',
  elevenlabs: 'ElevenLabs',
}
const ttsProviderOptions = computed(() => {
  const configured = runtimeStatus.ttsProviders?.length
    ? runtimeStatus.ttsProviders
    : [runtimeStatus.engine || 'edge'].filter(Boolean)
  const values = new Set(configured.map((item) => String(item).toLowerCase()))
  if (profileForm.ttsProvider) values.add(String(profileForm.ttsProvider).toLowerCase())
  return [...values]
})
const providerVoices = computed(() => {
  const provider = String(profileForm.ttsProvider || voiceCatalog.value?.engine || 'edge').toLowerCase()
  return (voiceCatalog.value?.voices || []).filter(
    (voice) => String(voice.provider || voice.locale || '').toLowerCase() === provider,
  )
})
const modelOptions = computed(() => {
  const connected = runtimeStatus.models?.length ? runtimeStatus.models : ['quicktalk', 'wav2lip']
  const values = new Set([...connected, profileForm.modelType || 'quicktalk'])
  return [...values].map((value) => ({
    value,
    label: `${MODEL_LABELS[value] || value}${connected.includes(value) ? '' : '（未连接）'}`,
  }))
})
function avatarSupportsModel(avatar: DigitalHumanAvatar, modelType: string) {
  if (String(modelType || '').toLowerCase() !== 'quicktalk') return true
  return Boolean(avatar.hasPreviewVideo)
}
const allAvatarChoices = computed<DigitalHumanAvatar[]>(() => {
  if (avatars.value.length) return avatars.value
  return [
    {
      avatarId: runtimeStatus.defaultAvatarId || 'companion',
      name: '肥鱼数字人',
      description: '',
      modelType: 'quicktalk',
      status: 'completed',
      createdAt: '',
      updatedAt: '',
      custom: false,
      hasPreviewVideo: true,
      personMode: 'single',
      width: 0,
      height: 0,
    },
  ]
})
const avatarOptions = computed(() => {
  const modelType = profileForm.modelType || runtimeStatus.model || 'quicktalk'
  const compatible = allAvatarChoices.value.filter((avatar) => avatarSupportsModel(avatar, modelType))
  return compatible.length ? compatible : allAvatarChoices.value
})
const avatarBaseOptions = computed(() => {
  const modelType = avatarForm.modelType || runtimeStatus.model || 'quicktalk'
  const compatible = allAvatarChoices.value.filter((avatar) => avatarSupportsModel(avatar, modelType))
  return compatible.length ? compatible : allAvatarChoices.value
})
const profileAvatarSupported = computed(() => {
  if (String(profileForm.modelType || 'quicktalk').toLowerCase() !== 'quicktalk') return true
  if (!avatars.value.length) return true
  const avatar = avatars.value.find((item) => item.avatarId === profileForm.avatarId)
  return !avatar || Boolean(avatar.hasPreviewVideo)
})

const profileDialogVisible = ref(false)
const editingProfileId = ref<number | null>(null)
const savingProfile = ref(false)
const profileForm = reactive<DigitalHumanProfileInput>(blankProfileForm())
const previewText = ref('你好，我是肥鱼数字人，很高兴为你服务。')
const previewing = ref(false)
const previewUrl = ref('')
const previewAudioRef = ref<HTMLAudioElement | null>(null)

const avatarDialogVisible = ref(false)
const creatingAvatar = ref(false)
const avatarForm = reactive({
  name: '',
  baseAvatarId: '',
  modelType: 'quicktalk',
  personMode: 'single' as 'single' | 'double',
  removeBackground: false,
  videoFile: null as File | null,
})
const avatarCreatedId = ref('')

const avatarEditDialogVisible = ref(false)
const savingAvatar = ref(false)
const avatarEditForm = reactive({ avatarId: '', personMode: 'single' as 'single' | 'double' })

const cloneDialogVisible = ref(false)
const cloningVoice = ref(false)
const cloneForm = reactive({
  provider: 'local_cosyvoice',
  targetModel: 'FunAudioLLM/Fun-CosyVoice3-0.5B-2512',
  displayLabel: '',
  promptText: '',
  audioFile: null as File | null,
})

function blankProfileForm(): DigitalHumanProfileInput {
  return {
    name: '',
    description: '',
    avatarId: runtimeStatus.defaultAvatarId || 'companion',
    modelType: runtimeStatus.model || 'quicktalk',
    ttsProvider: voiceCatalog.value?.engine || 'edge',
    voiceId: voiceCatalog.value?.defaultVoice || 'zh-CN-XiaoxiaoNeural',
    voiceName: '',
    voiceRate: 0,
    voicePitch: 0,
    voiceVolume: 0,
    extraConfig: '',
    enabled: true,
    sortOrder: profiles.value.length,
  }
}

function applyVoiceDefaults(voiceId: string) {
  const preset = providerVoices.value.find((item) => item.id === voiceId)
  if (preset) profileForm.voiceName = preset.name
  else if (!profileForm.voiceName) profileForm.voiceName = ''
}

function onVoicePresetChange(value: string) {
  applyVoiceDefaults(value)
  if (previewUrl.value) clearPreview()
}

function onTtsProviderChange(provider: string) {
  profileForm.ttsProvider = provider
  if (voiceCatalog.value && !providerVoices.value.some((voice) => voice.id === profileForm.voiceId)) {
    profileForm.voiceId =
      provider === voiceCatalog.value.engine
        ? voiceCatalog.value.defaultVoice || providerVoices.value[0]?.id || ''
        : providerVoices.value[0]?.id || ''
    profileForm.voiceName = ''
    applyVoiceDefaults(profileForm.voiceId)
  }
  if (previewUrl.value) clearPreview()
}

function avatarName(avatarId: string) {
  return avatars.value.find((item) => item.avatarId === avatarId)?.name || avatarId
}

function profileUsesAvatar(avatarId: string) {
  return profiles.value.some((item) => item.avatarId === avatarId)
}

function signed(value: number) {
  const number = Number(value || 0)
  return number > 0 ? `+${number}` : String(number)
}

function formatFileSize(bytes: number) {
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
  if (bytes >= 1024) return `${Math.round(bytes / 1024)} KB`
  return `${bytes} B`
}

function avatarStatusLabel(status: string) {
  return ({ pending: '排队中', running: '生成中', completed: '可使用', failed: '生成失败' } as Record<string, string>)[status] || status || '未知'
}

function avatarStatusType(status: string): 'success' | 'warning' | 'danger' | 'info' {
  if (status === 'completed') return 'success'
  if (status === 'failed') return 'danger'
  if (status === 'pending' || status === 'running') return 'warning'
  return 'info'
}

async function loadStatus() {
  try {
    const result = await getDigitalHumanRuntimeStatus()
    Object.assign(runtimeStatus, result)
  } catch (error) {
    runtimeStatus.available = false
    runtimeStatus.message = extractErrorMessage(error)
  }
}

async function loadProfiles() {
  profilesLoading.value = true
  try {
    profiles.value = await listDigitalHumanProfiles()
  } catch (error) {
    ElMessage.error(extractErrorMessage(error))
  } finally {
    profilesLoading.value = false
  }
}

async function loadVoices() {
  try {
    voiceCatalog.value = await getDigitalHumanVoices()
  } catch {
    voiceCatalog.value = null
  }
}

function revokeThumbnails() {
  for (const url of Object.values(avatarThumbnails)) URL.revokeObjectURL(url)
  Object.keys(avatarThumbnails).forEach((key) => delete avatarThumbnails[key])
}

async function loadThumbnails(items: DigitalHumanAvatar[]) {
  const generation = ++thumbnailGeneration
  revokeThumbnails()
  const queue = items.filter((item) => item.status !== 'pending' && item.status !== 'running')
  async function worker() {
    while (queue.length) {
      if (generation !== thumbnailGeneration) return
      const item = queue.shift()
      if (!item) return
      try {
        const blob = await getDigitalHumanAvatarThumbnail(item.avatarId)
        if (generation !== thumbnailGeneration) return
        avatarThumbnails[item.avatarId] = URL.createObjectURL(blob)
      } catch {
        // 部分历史形象没有缩略图，使用占位图即可。
      }
    }
  }
  await Promise.all(Array.from({ length: Math.min(2, queue.length) }, () => worker()))
}

async function refreshAvatars() {
  avatarsLoading.value = true
  try {
    const items = await listDigitalHumanAvatars()
    avatars.value = items
    // 缩略图在后台按低并发补齐，不阻塞形象列表和页面操作。
    void loadThumbnails(items)
  } catch (error) {
    avatars.value = []
    thumbnailGeneration += 1
    revokeThumbnails()
    if (runtimeStatus.available) ElMessage.error(extractErrorMessage(error))
  } finally {
    avatarsLoading.value = false
  }
}

async function refreshAll() {
  refreshing.value = true
  try {
    await Promise.all([loadStatus(), loadProfiles(), loadVoices(), refreshAvatars()])
  } finally {
    refreshing.value = false
  }
}

function openCreateProfile() {
  editingProfileId.value = null
  Object.assign(profileForm, blankProfileForm())
  applyVoiceDefaults(profileForm.voiceId)
  profileDialogVisible.value = true
}

function openEditProfile(row: DigitalHumanProfile) {
  editingProfileId.value = row.id || null
  Object.assign(profileForm, {
    name: row.name,
    description: row.description || '',
    avatarId: row.avatarId,
    modelType: row.modelType || 'quicktalk',
    ttsProvider: row.ttsProvider || 'edge',
    voiceId: row.voiceId,
    voiceName: row.voiceName || '',
    voiceRate: row.voiceRate || 0,
    voicePitch: row.voicePitch || 0,
    voiceVolume: row.voiceVolume || 0,
    extraConfig: row.extraConfig || '',
    enabled: row.enabled !== false,
    sortOrder: row.sortOrder || 0,
  })
  if (voiceCatalog.value) onTtsProviderChange(profileForm.ttsProvider)
  profileDialogVisible.value = true
}

async function saveProfile() {
  if (!profileForm.name.trim()) {
    ElMessage.warning('请填写配置名称')
    return
  }
  if (!profileForm.avatarId.trim()) {
    ElMessage.warning('请选择或填写数字人形象标识')
    return
  }
  if (!profileForm.voiceId.trim()) {
    ElMessage.warning('请选择或填写音色 ID')
    return
  }
  savingProfile.value = true
  try {
    const payload: DigitalHumanProfileInput = {
      ...profileForm,
      name: profileForm.name.trim(),
      description: profileForm.description.trim(),
      avatarId: profileForm.avatarId.trim(),
      voiceId: profileForm.voiceId.trim(),
      voiceName: profileForm.voiceName.trim(),
      extraConfig: profileForm.extraConfig.trim(),
    }
    if (editingProfileId.value) {
      await updateDigitalHumanProfile(editingProfileId.value, payload)
      ElMessage.success('数字人配置已更新')
    } else {
      await createDigitalHumanProfile(payload)
      ElMessage.success('数字人配置已创建')
    }
    profileDialogVisible.value = false
    await loadProfiles()
  } catch (error) {
    ElMessage.error(extractErrorMessage(error))
  } finally {
    savingProfile.value = false
  }
}

async function setDefaultProfile(row: DigitalHumanProfile) {
  if (!row.id) return
  try {
    await setDefaultDigitalHumanProfile(row.id)
    ElMessage.success(`已将“${row.name}”设为默认数字人`)
    await loadProfiles()
  } catch (error) {
    ElMessage.error(extractErrorMessage(error))
  }
}

async function removeProfile(row: DigitalHumanProfile) {
  if (!row.id) return
  try {
    await ElMessageBox.confirm(`确定删除数字人配置“${row.name}”吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteDigitalHumanProfile(row.id)
    ElMessage.success('数字人配置已删除')
    await loadProfiles()
  } catch (error) {
    ElMessage.error(extractErrorMessage(error))
  }
}

function clearPreview() {
  previewAudioRef.value?.pause()
  if (previewUrl.value) URL.revokeObjectURL(previewUrl.value)
  previewUrl.value = ''
}

async function playVoicePreview() {
  if (!profileForm.voiceId.trim()) {
    ElMessage.warning('请先填写音色 ID')
    return
  }
  if (!runtimeStatus.available) {
    ElMessage.warning('OpenTalking 服务未连接，暂时无法试听')
    return
  }
  previewing.value = true
  try {
    clearPreview()
    const blob = await previewDigitalHumanVoice({
      voiceId: profileForm.voiceId.trim(),
      text: previewText.value.trim() || '你好，我是肥鱼数字人。',
      ttsProvider: profileForm.ttsProvider,
    })
    previewUrl.value = URL.createObjectURL(blob)
    await nextTick()
    await previewAudioRef.value?.play().catch(() => undefined)
  } catch (error) {
    ElMessage.error(extractErrorMessage(error))
  } finally {
    previewing.value = false
  }
}

function openAvatarDialog() {
  Object.assign(avatarForm, {
    name: '',
    baseAvatarId: runtimeStatus.defaultAvatarId || avatars.value[0]?.avatarId || 'companion',
    modelType: runtimeStatus.model || 'quicktalk',
    personMode: 'single' as 'single' | 'double',
    removeBackground: false,
    videoFile: null,
  })
  avatarCreatedId.value = ''
  avatarDialogVisible.value = true
}

function onVideoPicked(event: Event) {
  const target = event.target as HTMLInputElement
  avatarForm.videoFile = target.files?.[0] || null
  avatarCreatedId.value = ''
}

async function submitAvatar() {
  if (!avatarForm.name.trim()) {
    ElMessage.warning('请填写形象名称')
    return
  }
  if (!avatarForm.videoFile) {
    ElMessage.warning('请选择人物视频文件')
    return
  }
  if (!runtimeStatus.available) {
    ElMessage.warning('OpenTalking 服务未连接，无法生成形象')
    return
  }
  creatingAvatar.value = true
  try {
    const result = await createDigitalHumanAvatar({
      videoFile: avatarForm.videoFile,
      name: avatarForm.name.trim(),
      baseAvatarId: avatarForm.baseAvatarId || undefined,
      modelType: avatarForm.modelType,
      personMode: avatarForm.personMode,
      removeBackground: avatarForm.removeBackground,
    })
    avatarCreatedId.value = result.avatarId
    ElMessage.success('数字人形象生成完成，可以在配置中选择使用')
    await refreshAvatars()
  } catch (error) {
    ElMessage.error(extractErrorMessage(error))
  } finally {
    creatingAvatar.value = false
  }
}

function openEditAvatar(avatar: DigitalHumanAvatar) {
  Object.assign(avatarEditForm, {
    avatarId: avatar.avatarId,
    personMode: avatar.personMode === 'double' ? 'double' : 'single',
  })
  avatarEditDialogVisible.value = true
}

async function saveAvatarEdit() {
  savingAvatar.value = true
  try {
    await updateDigitalHumanAvatar(avatarEditForm.avatarId, {
      personMode: avatarEditForm.personMode,
    })
    ElMessage.success('形象人物模式已更新')
    avatarEditDialogVisible.value = false
    await refreshAvatars()
  } catch (error) {
    ElMessage.error(extractErrorMessage(error))
  } finally {
    savingAvatar.value = false
  }
}

const CLONE_MODEL_DEFAULTS: Record<string, string> = {
  local_cosyvoice: 'FunAudioLLM/Fun-CosyVoice3-0.5B-2512',
  indextts: 'IndexTeam/IndexTTS-2',
  local_f5_tts: 'SWivid/F5-TTS/F5TTS_v1_Base',
  dashscope: 'cosyvoice-v3-flash',
  cosyvoice: 'cosyvoice-v3-flash',
  xiaomi_mimo: 'mimo-v2.5-tts-voiceclone',
}

function openCloneVoice() {
  Object.assign(cloneForm, {
    provider: profileForm.ttsProvider === 'edge' ? 'local_cosyvoice' : profileForm.ttsProvider,
    targetModel: CLONE_MODEL_DEFAULTS[profileForm.ttsProvider] || CLONE_MODEL_DEFAULTS.local_cosyvoice,
    displayLabel: '',
    promptText: '',
    audioFile: null,
  })
  applyCloneModelDefault()
  cloneDialogVisible.value = true
}

function applyCloneModelDefault() {
  cloneForm.targetModel = CLONE_MODEL_DEFAULTS[cloneForm.provider] || ''
}

function onCloneAudioPicked(event: Event) {
  const target = event.target as HTMLInputElement
  cloneForm.audioFile = target.files?.[0] || null
}

async function submitVoiceClone() {
  if (!cloneForm.displayLabel.trim()) {
    ElMessage.warning('请填写音色名称')
    return
  }
  if (!cloneForm.targetModel.trim()) {
    ElMessage.warning('请填写目标模型 ID')
    return
  }
  if (!cloneForm.audioFile) {
    ElMessage.warning('请选择参考音频')
    return
  }
  if (cloneForm.audioFile.size > 12 * 1024 * 1024) {
    ElMessage.warning('参考音频不能超过 12MB')
    return
  }
  if (!runtimeStatus.available) {
    ElMessage.warning('OpenTalking 服务未连接，无法克隆音色')
    return
  }
  cloningVoice.value = true
  try {
    const result = await cloneDigitalHumanVoice({
      audio: cloneForm.audioFile,
      provider: cloneForm.provider,
      targetModel: cloneForm.targetModel.trim(),
      displayLabel: cloneForm.displayLabel.trim(),
      promptText: cloneForm.promptText.trim() || undefined,
    })
    ElMessage.success(`音色“${result.displayLabel || cloneForm.displayLabel}”克隆完成`)
    cloneDialogVisible.value = false
    await loadVoices()
    profileForm.ttsProvider = result.provider || cloneForm.provider
    if (result.voiceId) {
      profileForm.voiceId = result.voiceId
      profileForm.voiceName = result.displayLabel || cloneForm.displayLabel
    }
  } catch (error) {
    ElMessage.error(extractErrorMessage(error))
  } finally {
    cloningVoice.value = false
  }
}

async function removeAvatar(avatar: DigitalHumanAvatar) {
  try {
    await ElMessageBox.confirm(`确定删除数字人形象“${avatar.name || avatar.avatarId}”吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteDigitalHumanAvatar(avatar.avatarId)
    ElMessage.success('数字人形象已删除')
    await refreshAvatars()
  } catch (error) {
    ElMessage.error(extractErrorMessage(error))
  }
}

onMounted(refreshAll)
onBeforeUnmount(() => {
  thumbnailGeneration += 1
  clearPreview()
  revokeThumbnails()
})
</script>

<style scoped>
.digital-human-view {
  min-height: 100%;
}

.head-status {
  display: flex;
  align-items: center;
  gap: 10px;
}

.runtime-address {
  max-width: 250px;
  overflow: hidden;
  color: var(--text-3);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.service-alert {
  margin-bottom: 16px;
}

.section-card {
  margin-bottom: 16px;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 14px;
  background: var(--bg-card);
  box-shadow: var(--hg-shadow);
}

.section-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  padding: 18px 22px 15px;
  border-bottom: 1px solid var(--line-soft);
}

.section-head h2 {
  margin: 0;
  color: var(--text-1);
  font-size: 16px;
  font-weight: 650;
}

.section-head p {
  margin: 5px 0 0;
  color: var(--text-3);
  font-size: 12px;
  line-height: 1.6;
}

.section-actions {
  display: flex;
  flex: none;
  gap: 8px;
}

.profile-table {
  width: 100%;
}

.profile-table :deep(.el-table__header th) {
  background: var(--bg-soft);
  color: var(--text-2);
  font-size: 12px;
  font-weight: 600;
}

.profile-name-cell,
.voice-cell {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 3px;
}

.profile-name-line {
  display: flex;
  align-items: center;
  gap: 7px;
}

.profile-name-cell span,
.voice-cell span,
.voice-cell small {
  overflow: hidden;
  color: var(--text-3);
  font-size: 11px;
  line-height: 1.45;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.voice-cell small {
  color: var(--text-2);
}

.avatar-cell {
  display: flex;
  align-items: center;
  gap: 9px;
  min-width: 0;
}

.avatar-cell img,
.avatar-mini-placeholder {
  width: 36px;
  height: 36px;
  flex: none;
  border-radius: 9px;
  object-fit: cover;
  background: #e8f1f4;
}

.avatar-mini-placeholder {
  display: grid;
  place-items: center;
  color: #4b8191;
  font-size: 13px;
  font-weight: 700;
}

.avatar-cell div {
  display: flex;
  min-width: 0;
  flex-direction: column;
  gap: 2px;
}

.avatar-cell strong {
  overflow: hidden;
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.avatar-cell code,
.avatar-card code {
  overflow: hidden;
  color: var(--text-3);
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 10px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.engine-cell {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
  color: var(--text-3);
  font-size: 11px;
}

.row-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 0 2px;
}

.avatar-loading {
  padding: 36px;
  color: var(--text-3);
  font-size: 13px;
  text-align: center;
}

.avatar-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 14px;
  padding: 18px 22px 22px;
}

.avatar-card {
  overflow: hidden;
  border: 1px solid var(--line-soft);
  border-radius: 12px;
  background: #fff;
  transition: transform 0.16s ease, box-shadow 0.16s ease;
}

.avatar-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 24px rgba(31, 63, 74, 0.09);
}

.avatar-cover {
  position: relative;
  aspect-ratio: 4 / 3;
  overflow: hidden;
  background: linear-gradient(145deg, #eef6f8, #dcebf0);
}

.avatar-cover img {
  width: 100%;
  height: 100%;
  display: block;
  object-fit: cover;
  object-position: 50% 18%;
}

.avatar-cover-empty {
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
  color: #4d8999;
  font-size: 38px;
  font-weight: 800;
}

.avatar-status {
  position: absolute;
  top: 9px;
  right: 9px;
}

.avatar-card-body {
  display: flex;
  min-height: 124px;
  flex-direction: column;
  gap: 4px;
  padding: 12px 13px 10px;
}

.avatar-card-body p {
  min-height: 34px;
  margin: 2px 0 6px;
  overflow: hidden;
  color: var(--text-3);
  font-size: 11px;
  line-height: 1.55;
  display: -webkit-box;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.avatar-card-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: auto;
}

.model-pill {
  padding: 2px 7px;
  border-radius: 100px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 10px;
}

.generation-list {
  margin: 0 22px 22px;
  padding: 13px 15px;
  border: 1px solid var(--line-soft);
  border-radius: 10px;
  background: var(--bg-soft);
}

.generation-title {
  margin-bottom: 10px;
  color: var(--text-2);
  font-size: 12px;
  font-weight: 650;
}

.generation-item + .generation-item {
  margin-top: 13px;
}

.generation-meta,
.task-box-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 6px;
  color: var(--text-2);
  font-size: 12px;
}

.generation-error {
  margin: 7px 0 0;
  color: #cf3341;
  font-size: 11px;
  line-height: 1.5;
}

.digital-human-form {
  padding-top: 2px;
}

.form-grid {
  display: grid;
  gap: 14px;
}

.form-grid.two {
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.form-grid.three {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.digital-human-form :deep(.el-form-item),
.avatar-form :deep(.el-form-item) {
  margin-bottom: 16px;
}

.digital-human-form :deep(.el-form-item__label),
.avatar-form :deep(.el-form-item__label) {
  color: var(--text-2);
  font-size: 12px;
  font-weight: 600;
}

.field-hint {
  width: 100%;
  margin-top: 5px;
  color: var(--text-3);
  font-size: 11px;
  line-height: 1.55;
}

.voice-panel {
  margin-bottom: 17px;
  padding: 15px 16px 4px;
  border: 1px solid rgba(38, 132, 145, 0.17);
  border-radius: 12px;
  background: linear-gradient(180deg, rgba(235, 248, 249, 0.7), rgba(255, 255, 255, 0.9));
}

.voice-panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 13px;
}

.voice-panel-head > div {
  display: flex;
  align-items: center;
  gap: 10px;
}

.voice-panel-head strong {
  color: var(--text-1);
  font-size: 13px;
}

.voice-panel-head span {
  color: var(--text-3);
  font-size: 11px;
}

.voice-option {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.voice-option span {
  color: var(--text-3);
  font-size: 11px;
}

.preview-row {
  display: flex;
  align-items: center;
  gap: 9px;
  margin-bottom: 12px;
}

.preview-row :deep(.el-input) {
  min-width: 220px;
  flex: 1;
}

.preview-audio {
  width: 190px;
  height: 32px;
}

.switch-row {
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--text-3);
  font-size: 11px;
}

.video-picker {
  position: relative;
  display: flex;
  width: 100%;
  min-height: 92px;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 5px;
  padding: 18px;
  border: 1px dashed #b7cbd1;
  border-radius: 10px;
  background: var(--bg-soft);
  color: var(--text-2);
  cursor: pointer;
  text-align: center;
}

.video-picker:hover,
.video-picker.selected {
  border-color: var(--brand);
  background: var(--brand-tint);
}

.video-picker input {
  position: absolute;
  inset: 0;
  opacity: 0;
  cursor: pointer;
}

.video-picker span {
  color: var(--text-3);
  font-size: 11px;
}

.task-box {
  margin-top: 4px;
  padding: 13px 14px;
  border: 1px solid var(--line-soft);
  border-radius: 10px;
  background: var(--bg-soft);
}

.task-hint {
  margin: 7px 0 0;
  color: var(--text-3);
  font-size: 11px;
}

@media (max-width: 900px) {
  .section-head,
  .page-head {
    flex-wrap: wrap;
  }

  .form-grid.two,
  .form-grid.three {
    grid-template-columns: 1fr;
  }

  .preview-row {
    flex-wrap: wrap;
  }
}
</style>
