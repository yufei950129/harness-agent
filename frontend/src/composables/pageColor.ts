import { computed, ref, watch } from 'vue'

export type PageColorMode =
  | 'cloud'
  | 'white'
  | 'dark'
  | 'system'
  | 'butterfly'
  | 'ink'
  | 'brush'
  | 'ada'
  | 'scroll'
  | 'summer'
  | 'circles'
  | 'branch'
  | 'pasture'
  | 'wings'
  | 'whimsy'
  | 'migration'
  | 'wind'
  | 'ripple'
  | 'snow'
  | 'classic'
  | 'coming'

export interface PageColorOption {
  value: PageColorMode
  label: string
  color: string
  preview: string
  disabled?: boolean
}

interface ThemePalette {
  page: string
  sidebar: string
  card: string
  muted: string
  hover: string
  active: string
  line: string
  lineSoft: string
  text1: string
  text2: string
  text3: string
  brand: string
  brandHover: string
  brandLight: string
  brandTint: string
  brandPill: string
  input: string
  composer: string
  assistantBubble: string
  userBubble: string
  userBubbleText: string
  codeBg: string
  shadow: string
}

const PAGE_COLOR_STORAGE_KEY = 'harness-page-color'
const PAGE_COLOR_VERSION_KEY = 'harness-page-color-version'
const PAGE_COLOR_VERSION = '2'
export const DEFAULT_PAGE_COLOR: PageColorMode = 'white'

const LIGHT_PALETTE: ThemePalette = {
  page: '#f4f7f5',
  sidebar: '#eef2f0',
  card: '#ffffff',
  muted: '#f8faf9',
  hover: '#e8eeeb',
  active: '#dcebe6',
  line: '#dfe6e3',
  lineSoft: '#ebf0ee',
  text1: '#111816',
  text2: '#5f6c67',
  text3: '#8b9892',
  brand: '#0f766e',
  brandHover: '#0b615a',
  brandLight: '#14b8a6',
  brandTint: '#edf9f6',
  brandPill: '#d9f1ea',
  input: '#ffffff',
  composer: '#ffffff',
  assistantBubble: '#f3f6f5',
  userBubble: '#0f766e',
  userBubbleText: '#ffffff',
  codeBg: '#f3f5f4',
  shadow: '0 1px 2px rgba(15, 32, 26, 0.05)',
}

const DARK_PALETTE: ThemePalette = {
  page: '#111719',
  sidebar: '#171d1f',
  card: '#20272a',
  muted: '#1a2123',
  hover: '#293235',
  active: '#273e3b',
  line: '#354044',
  lineSoft: '#293236',
  text1: '#edf2f0',
  text2: '#abb6b2',
  text3: '#798581',
  brand: '#55c8b8',
  brandHover: '#70d5c7',
  brandLight: '#78ddcf',
  brandTint: '#17322f',
  brandPill: '#1d3a36',
  input: '#1b2225',
  composer: '#20272a',
  assistantBubble: '#1d2427',
  userBubble: '#237c6d',
  userBubbleText: '#ffffff',
  codeBg: '#182023',
  shadow: '0 1px 2px rgba(0, 0, 0, 0.24)',
}

const WHITE_PALETTE: ThemePalette = {
  page: '#ffffff',
  sidebar: '#ffffff',
  card: '#ffffff',
  muted: '#fafafa',
  hover: '#f5f5f5',
  active: '#eceef0',
  line: '#e5e7eb',
  lineSoft: '#f0f1f3',
  text1: '#171717',
  text2: '#525252',
  text3: '#737373',
  brand: '#0f766e',
  brandHover: '#0b615a',
  brandLight: '#14b8a6',
  brandTint: '#effaf7',
  brandPill: '#d9f1ea',
  input: '#ffffff',
  composer: '#ffffff',
  assistantBubble: '#fafafa',
  userBubble: '#0f766e',
  userBubbleText: '#ffffff',
  codeBg: '#f6f7f8',
  shadow: '0 1px 2px rgba(15, 23, 42, 0.04)',
}

const THEME_PALETTES: Record<PageColorMode, ThemePalette> = {
  cloud: LIGHT_PALETTE,
  white: WHITE_PALETTE,
  dark: DARK_PALETTE,
  system: LIGHT_PALETTE,
  butterfly: {
    ...LIGHT_PALETTE,
    page: '#f7f7ef',
    sidebar: '#eef1e5',
    card: '#fffefa',
    muted: '#f4f5eb',
    hover: '#e8eddf',
    active: '#e3ead7',
    line: '#dfe5d7',
    lineSoft: '#edf1e9',
    text1: '#20251d',
    text2: '#626b5c',
    text3: '#8f9788',
    brand: '#536e4c',
    brandHover: '#42593d',
    brandLight: '#7e9d73',
    brandTint: '#eef5e9',
    brandPill: '#dfeacf',
    assistantBubble: '#f3f5ed',
    userBubble: '#5b7653',
  },
  ink: {
    ...LIGHT_PALETTE,
    page: '#fff9e9',
    sidebar: '#f7edcf',
    card: '#fffdf7',
    muted: '#fbf3df',
    hover: '#f4ead0',
    active: '#f1e2b4',
    line: '#e8dcc2',
    lineSoft: '#f2ead9',
    text1: '#2d2920',
    text2: '#766b55',
    text3: '#a2957d',
    brand: '#956819',
    brandHover: '#7c5410',
    brandLight: '#c08b2e',
    brandTint: '#fff3cd',
    brandPill: '#f3e2ac',
    input: '#fffdf7',
    composer: '#fffdf7',
    assistantBubble: '#fffdf8',
    userBubble: '#8d641d',
    codeBg: '#f8efda',
    shadow: '0 1px 2px rgba(92, 67, 20, 0.06)',
  },
  brush: {
    ...LIGHT_PALETTE,
    page: '#f5f3ed',
    sidebar: '#ebe9e2',
    card: '#fefdf9',
    muted: '#f5f3ed',
    hover: '#e6e4dc',
    active: '#deddd3',
    line: '#dad8cf',
    lineSoft: '#ebe9e2',
    text1: '#242522',
    text2: '#686a64',
    text3: '#93958e',
    brand: '#59625d',
    brandHover: '#424b46',
    brandLight: '#7a857f',
    brandTint: '#eff1ed',
    brandPill: '#e1e5df',
    assistantBubble: '#f4f3ed',
    userBubble: '#5b655f',
  },
  ada: {
    ...LIGHT_PALETTE,
    page: '#f0f5fb',
    sidebar: '#e7eef7',
    card: '#fbfdff',
    muted: '#f1f6fc',
    hover: '#e3edf8',
    active: '#d8e7f7',
    line: '#d8e3ef',
    lineSoft: '#eaf1f8',
    text1: '#172435',
    text2: '#5d6e82',
    text3: '#8d9bad',
    brand: '#476f9e',
    brandHover: '#365b85',
    brandLight: '#6f9aca',
    brandTint: '#edf5fe',
    brandPill: '#dbeafb',
    assistantBubble: '#f1f5fa',
    userBubble: '#4c78aa',
    codeBg: '#eef4fa',
  },
  scroll: {
    ...LIGHT_PALETTE,
    page: '#f5f1e5',
    sidebar: '#ece7d5',
    card: '#fdfbf3',
    muted: '#f7f3e8',
    hover: '#eee8d7',
    active: '#e3dcc4',
    line: '#ded6c2',
    lineSoft: '#ede7d8',
    text1: '#26251d',
    text2: '#6e6b5a',
    text3: '#98937f',
    brand: '#647557',
    brandHover: '#4f6044',
    brandLight: '#879a75',
    brandTint: '#eef3e6',
    brandPill: '#e0e9d4',
    assistantBubble: '#f4f1e7',
    userBubble: '#68795b',
    codeBg: '#f1eddf',
  },
  summer: {
    ...LIGHT_PALETTE,
    page: '#f8f5e7',
    sidebar: '#edf1df',
    card: '#fffdf5',
    muted: '#f7f6ea',
    hover: '#eaf0dd',
    active: '#dfe9ca',
    line: '#dce4cf',
    lineSoft: '#edf1e5',
    text1: '#22271d',
    text2: '#66715d',
    text3: '#909b83',
    brand: '#5f7d45',
    brandHover: '#4b6634',
    brandLight: '#88aa67',
    brandTint: '#eef6e5',
    brandPill: '#deebcf',
    assistantBubble: '#f5f4e9',
    userBubble: '#66854d',
  },
  circles: {
    ...LIGHT_PALETTE,
    page: '#fcf4e8',
    sidebar: '#f6eadb',
    card: '#fffaf3',
    muted: '#fcf4e9',
    hover: '#f5e9dc',
    active: '#f1ddce',
    line: '#ead8c8',
    lineSoft: '#f5e9dc',
    text1: '#31261f',
    text2: '#78685c',
    text3: '#a59284',
    brand: '#b16f53',
    brandHover: '#92583f',
    brandLight: '#d19a80',
    brandTint: '#fff1e8',
    brandPill: '#f5dfd2',
    assistantBubble: '#fbf3ea',
    userBubble: '#b77659',
  },
  branch: {
    ...LIGHT_PALETTE,
    page: '#f5f4ee',
    sidebar: '#ecebe4',
    card: '#fdfcf8',
    muted: '#f6f5ef',
    hover: '#e9e8e1',
    active: '#e1e1d7',
    line: '#ddddd4',
    lineSoft: '#ecebe5',
    text1: '#242620',
    text2: '#6b6e62',
    text3: '#96998d',
    brand: '#697761',
    brandHover: '#52604a',
    brandLight: '#8d9c84',
    brandTint: '#f0f4ed',
    brandPill: '#e3eadd',
    assistantBubble: '#f4f3ee',
    userBubble: '#6d7a65',
  },
  pasture: {
    ...LIGHT_PALETTE,
    page: '#f3f8ed',
    sidebar: '#e9f1df',
    card: '#fcfef8',
    muted: '#f3f8ed',
    hover: '#e5f0da',
    active: '#d8e9c8',
    line: '#d7e4cd',
    lineSoft: '#eaf2e3',
    text1: '#1d271a',
    text2: '#5f7057',
    text3: '#8d9b85',
    brand: '#4f7b43',
    brandHover: '#3d6532',
    brandLight: '#76a864',
    brandTint: '#edf8e8',
    brandPill: '#dcefd3',
    assistantBubble: '#f2f7ec',
    userBubble: '#578047',
  },
  wings: {
    ...LIGHT_PALETTE,
    page: '#fbf5fa',
    sidebar: '#f3e9f2',
    card: '#fffaff',
    muted: '#fbf4fa',
    hover: '#f2e6f1',
    active: '#ead9e9',
    line: '#e6d7e3',
    lineSoft: '#f3eaf1',
    text1: '#2b202a',
    text2: '#746070',
    text3: '#a08e9b',
    brand: '#8a5c82',
    brandHover: '#71456a',
    brandLight: '#b184a9',
    brandTint: '#fbf0f8',
    brandPill: '#f0dcec',
    assistantBubble: '#f9f2f8',
    userBubble: '#8f6288',
  },
  whimsy: {
    ...LIGHT_PALETTE,
    page: '#f7f5fb',
    sidebar: '#eeeafa',
    card: '#fdfbff',
    muted: '#f6f3fb',
    hover: '#eee8f8',
    active: '#e4daf5',
    line: '#ded5ed',
    lineSoft: '#f0eaf8',
    text1: '#241f32',
    text2: '#69607a',
    text3: '#958ba7',
    brand: '#70568f',
    brandHover: '#584173',
    brandLight: '#9a7bb8',
    brandTint: '#f5effc',
    brandPill: '#eadcf7',
    assistantBubble: '#f6f2fa',
    userBubble: '#755b94',
  },
  migration: {
    ...LIGHT_PALETTE,
    page: '#edf7fb',
    sidebar: '#e2f0f6',
    card: '#fbfeff',
    muted: '#eff8fc',
    hover: '#e0f0f7',
    active: '#d0e8f2',
    line: '#d2e5ee',
    lineSoft: '#e8f3f8',
    text1: '#17262d',
    text2: '#586f79',
    text3: '#879da7',
    brand: '#357e9e',
    brandHover: '#286a87',
    brandLight: '#62a9c7',
    brandTint: '#eaf8fe',
    brandPill: '#d5eff9',
    assistantBubble: '#eff7fa',
    userBubble: '#3984a5',
    codeBg: '#eaf4f8',
  },
  wind: {
    ...LIGHT_PALETTE,
    page: '#eff8ed',
    sidebar: '#e7f2df',
    card: '#fbfefa',
    muted: '#f0f8ee',
    hover: '#e3f0df',
    active: '#d4e8ce',
    line: '#d6e5d1',
    lineSoft: '#e8f2e5',
    text1: '#1c2819',
    text2: '#5e7157',
    text3: '#8b9b84',
    brand: '#4f8045',
    brandHover: '#3b6932',
    brandLight: '#76ad67',
    brandTint: '#ebf9e7',
    brandPill: '#d8efd1',
    assistantBubble: '#eff8ec',
    userBubble: '#54894a',
  },
  ripple: {
    ...LIGHT_PALETTE,
    page: '#eef7fb',
    sidebar: '#e4f1f8',
    card: '#fbffff',
    muted: '#f0f9fc',
    hover: '#e2f2f9',
    active: '#d3eaf4',
    line: '#d4e6ef',
    lineSoft: '#e9f4f9',
    text1: '#17262d',
    text2: '#59717c',
    text3: '#889ea8',
    brand: '#397d9b',
    brandHover: '#2a6884',
    brandLight: '#68a8c3',
    brandTint: '#ebf8fe',
    brandPill: '#d6effa',
    assistantBubble: '#eff8fb',
    userBubble: '#3b83a2',
  },
  snow: {
    ...LIGHT_PALETTE,
    page: '#f1f4f7',
    sidebar: '#e8edf2',
    card: '#fcfdff',
    muted: '#f2f5f8',
    hover: '#e4ebf1',
    active: '#d9e3eb',
    line: '#d8e1e8',
    lineSoft: '#eaf0f4',
    text1: '#1b242b',
    text2: '#61707b',
    text3: '#8d9aa3',
    brand: '#536f88',
    brandHover: '#405a71',
    brandLight: '#7f9db7',
    brandTint: '#eef5fb',
    brandPill: '#ddebf6',
    assistantBubble: '#f1f5f8',
    userBubble: '#5a7893',
  },
  classic: {
    ...LIGHT_PALETTE,
    page: '#edf4fe',
    sidebar: '#e3eefb',
    card: '#fbfdff',
    muted: '#eff6fe',
    hover: '#e1edfb',
    active: '#d3e5fa',
    line: '#d5e3f3',
    lineSoft: '#e9f1fb',
    text1: '#172233',
    text2: '#5a6c82',
    text3: '#8997aa',
    brand: '#3677c9',
    brandHover: '#2864ad',
    brandLight: '#67a1e8',
    brandTint: '#edf6ff',
    brandPill: '#dbeafd',
    assistantBubble: '#f0f5fb',
    userBubble: '#3c7ed1',
    codeBg: '#edf3fa',
  },
  coming: LIGHT_PALETTE,
}

export const pageColors: PageColorOption[] = [
  {
    value: 'cloud',
    label: '浅色',
    color: '#f4f7f5',
    preview: 'linear-gradient(135deg,#f8fafb 0%,#edf3f0 54%,#dfece6 100%)',
  },
  {
    value: 'white',
    label: '白色',
    color: '#ffffff',
    preview: 'linear-gradient(135deg,#ffffff 0%,#ffffff 68%,#f1f2f3 100%)',
  },
  {
    value: 'dark',
    label: '深色',
    color: '#111719',
    preview: 'linear-gradient(135deg,#1d2528 0%,#111719 58%,#263136 100%)',
  },
  {
    value: 'system',
    label: '跟随系统',
    color: '#f4f7f5',
    preview: 'linear-gradient(90deg,#f8fafb 0 48%,#20282b 48% 100%)',
  },
  {
    value: 'butterfly',
    label: '庄周捕蝶',
    color: '#f7f7f3',
    preview:
      'radial-gradient(circle at 76% 28%,#f0b6cf 0 4%,transparent 5%),linear-gradient(135deg,#fafbf7,#eef2e8 58%,#e7ebdf)',
  },
  {
    value: 'ink',
    label: '大雪·案头生香',
    color: '#f5f2ed',
    preview:
      'radial-gradient(circle at 25% 28%,#d7ccbd 0 8%,transparent 9%),linear-gradient(140deg,#f9f6f0,#eee9df 60%,#e7dfd2)',
  },
  {
    value: 'brush',
    label: '执笔',
    color: '#f6f4ef',
    preview: 'linear-gradient(150deg,#f8f6f1 0 48%,#cdd4d0 49% 51%,#f5f1e9 52% 100%)',
  },
  {
    value: 'ada',
    label: '你好，Ada',
    color: '#f3f5f8',
    preview:
      'radial-gradient(circle at 28% 32%,#6a8fb7 0 8%,transparent 9%),linear-gradient(135deg,#edf2f8,#dce7f2 62%,#c7d7e8)',
  },
  {
    value: 'scroll',
    label: '青岚画卷',
    color: '#f3f2eb',
    preview:
      'linear-gradient(160deg,#f8f4e9,#dfd5b5 44%,#859b78 45% 64%,#d7e0bf 65%)',
  },
  {
    value: 'summer',
    label: '夏日原野',
    color: '#f6f4e8',
    preview:
      'linear-gradient(180deg,#b9d8ec 0 44%,#dfcd86 45% 67%,#7c9b62 68% 100%)',
  },
  {
    value: 'circles',
    label: '同心圆',
    color: '#fbf6ea',
    preview:
      'radial-gradient(circle at 50% 55%,#f7d98f 0 8%,#efb3ad 9% 18%,#d9d5ec 19% 28%,#f8edc9 29% 38%,transparent 39%)',
  },
  {
    value: 'branch',
    label: '折枝',
    color: '#f8f7f2',
    preview:
      'radial-gradient(ellipse at 52% 52%,#a8b4a5 0 5%,transparent 6%),linear-gradient(135deg,#faf9f5,#f0eee7)',
  },
  {
    value: 'pasture',
    label: '晴天牧场',
    color: '#f4f8ef',
    preview:
      'linear-gradient(180deg,#a9d9ef 0 42%,#8fbe72 43% 72%,#d8e6b8 73% 100%)',
  },
  {
    value: 'wings',
    label: '语翼',
    color: '#fbf6fb',
    preview: 'conic-gradient(from 40deg at 50% 55%,#f8d9ec,#d9e6fa,#f5efbd,#f8d9ec)',
  },
  {
    value: 'whimsy',
    label: '奇思妙想',
    color: '#f8f7fb',
    preview:
      'radial-gradient(circle at 18% 22%,#f3b6c9 0 2%,transparent 3%),radial-gradient(circle at 76% 68%,#9bc9f0 0 2%,transparent 3%),linear-gradient(135deg,#faf9fd,#ece8f7)',
  },
  {
    value: 'migration',
    label: '洄游',
    color: '#eef7fb',
    preview:
      'repeating-radial-gradient(circle at 50% 50%,#d9eff8 0 8px,#c5e6f4 9px 16px,#eef8fc 17px 24px)',
  },
  {
    value: 'wind',
    label: '有风',
    color: '#f1f7ef',
    preview:
      'linear-gradient(180deg,#c8e5ee 0 40%,#93c47a 41% 65%,#d5e8b4 66% 100%)',
  },
  {
    value: 'ripple',
    label: '涟漪',
    color: '#eef6fa',
    preview:
      'repeating-radial-gradient(circle at 58% 52%,transparent 0 9px,#b9dcf0 10px 12px,transparent 13px 20px)',
  },
  {
    value: 'snow',
    label: '小雪·钟鼓楼',
    color: '#f2f4f6',
    preview:
      'linear-gradient(180deg,#dce8ef 0 44%,#c9b9a6 45% 67%,#eef2f4 68% 100%)',
  },
  {
    value: 'classic',
    label: '经典蓝',
    color: '#edf3fb',
    preview:
      'radial-gradient(circle at 66% 48%,#202b35 0 8%,transparent 9%),linear-gradient(135deg,#f8fbff,#dceafb)',
  },
  {
    value: 'coming',
    label: '敬请期待',
    color: '#f4f5f5',
    preview: 'linear-gradient(135deg,#f7f8f8,#e9ecec)',
    disabled: true,
  },
]

function readPageColor(): PageColorMode {
  try {
    let saved = localStorage.getItem(PAGE_COLOR_STORAGE_KEY)
    const version = localStorage.getItem(PAGE_COLOR_VERSION_KEY)
    // 旧版本会把默认浅色写入本地；仅迁移一次，之后用户仍可主动选择浅色。
    if (saved === 'cloud' && version !== PAGE_COLOR_VERSION) {
      saved = DEFAULT_PAGE_COLOR
      localStorage.setItem(PAGE_COLOR_STORAGE_KEY, saved)
    }
    localStorage.setItem(PAGE_COLOR_VERSION_KEY, PAGE_COLOR_VERSION)
    return pageColors.some((option) => option.value === saved && !option.disabled)
      ? (saved as PageColorMode)
      : DEFAULT_PAGE_COLOR
  } catch {
    return DEFAULT_PAGE_COLOR
  }
}

const pageColor = ref<PageColorMode>(readPageColor())
const systemDark = ref(
  typeof window !== 'undefined' && window.matchMedia
    ? window.matchMedia('(prefers-color-scheme: dark)').matches
    : false,
)

if (typeof window !== 'undefined' && window.matchMedia) {
  window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', (event) => {
    systemDark.value = event.matches
  })
}

const selectedTheme = computed(
  () => pageColors.find((option) => option.value === pageColor.value) ?? pageColors[0],
)

const activePalette = computed(() => {
  if (pageColor.value === 'system') {
    return systemDark.value ? DARK_PALETTE : LIGHT_PALETTE
  }
  return THEME_PALETTES[pageColor.value] ?? LIGHT_PALETTE
})

const pageColorValue = computed(() =>
  pageColor.value === 'system'
    ? systemDark.value
      ? '#111719'
      : '#f4f7f5'
    : activePalette.value.page,
)

const themeClass = computed(() => {
  if (pageColor.value === 'dark' || (pageColor.value === 'system' && systemDark.value)) {
    return 'theme-dark'
  }
  return ''
})

const themeVars = computed<Record<string, string>>(() => {
  const palette = activePalette.value
  return {
    '--bg-page': palette.page,
    '--bg-sidebar': palette.sidebar,
    '--bg-card': palette.card,
    '--bg-card-muted': palette.muted,
    '--bg-hover': palette.hover,
    '--bg-active': palette.active,
    '--bg-input': palette.input,
    '--composer-bg': palette.composer,
    '--line': palette.line,
    '--line-soft': palette.lineSoft,
    '--text-1': palette.text1,
    '--text-2': palette.text2,
    '--text-3': palette.text3,
    '--brand': palette.brand,
    '--brand-hover': palette.brandHover,
    '--brand-dark': palette.brandHover,
    '--brand-light': palette.brandLight,
    '--brand-tint': palette.brandTint,
    '--brand-pill': palette.brandPill,
    '--assistant-bubble': palette.assistantBubble,
    '--user-bubble': palette.userBubble,
    '--user-bubble-text': palette.userBubbleText,
    '--code-bg': palette.codeBg,
    '--hg-shadow': palette.shadow,
    '--el-color-primary': palette.brand,
    '--el-color-primary-light-3': palette.brandLight,
    '--el-color-primary-light-5': palette.brandLight,
    '--el-color-primary-light-7': palette.brandTint,
    '--el-color-primary-light-9': palette.brandTint,
    '--el-border-color': palette.line,
    '--el-border-color-light': palette.lineSoft,
    '--el-bg-color': palette.card,
    '--el-bg-color-page': palette.page,
    '--el-bg-color-overlay': palette.card,
    '--el-fill-color-blank': palette.card,
    '--el-fill-color-light': palette.muted,
    '--el-fill-color-lighter': palette.muted,
    '--el-text-color-primary': palette.text1,
    '--el-text-color-regular': palette.text2,
  }
})

watch(
  pageColor,
  (mode) => {
    try {
      localStorage.setItem(PAGE_COLOR_STORAGE_KEY, mode)
    } catch {
      // 浏览器禁用本地存储时仍允许当前页面内切换。
    }
  },
  { immediate: true },
)

watch(
  themeVars,
  (vars) => {
    if (typeof document === 'undefined') return
    const root = document.documentElement
    for (const [name, value] of Object.entries(vars)) {
      root.style.setProperty(name, value)
    }
    root.style.colorScheme = themeClass.value === 'theme-dark' ? 'dark' : 'light'
  },
  { immediate: true },
)

function setPageColor(mode: PageColorMode) {
  if (pageColors.some((option) => option.value === mode && !option.disabled)) {
    pageColor.value = mode
  }
}

/** 页面级显示偏好；不依赖业务 store，避免热更新或业务状态异常影响页面挂载。 */
export function usePageColorSettings() {
  return {
    pageColor,
    pageColorValue,
    pageColors,
    selectedTheme,
    themeClass,
    themeVars,
    setPageColor,
  }
}
