/**
 * ```svg 围栏代码块渲染。
 *
 * <p>模型产出的 SVG 属于不可信内容：它可以携带 {@code <script>}、{@code onload}、
 * {@code foreignObject} 以及外链资源。因此这里做两层防护：</p>
 *
 * <ol>
 *   <li>白名单净化：只保留绘图相关的标签与属性，其余整棵子树丢弃；</li>
 *   <li>隔离渲染：净化结果放进 {@code <iframe sandbox="">} 的 srcdoc，
 *       脚本被浏览器直接禁用，且拥有独立 origin，id 不会与宿主页面冲突。</li>
 * </ol>
 *
 * <p>流式输出期间 SVG 一定是残缺 XML，此时只返回占位块，等定稿后再渲染，
 * 避免每来一个 delta 就重建一次 iframe 造成闪烁。</p>
 */

import { buildSandboxToolbar } from './htmlBlock'

/** 允许保留的标签（小写比较，XML 解析会保留 linearGradient 这类驼峰名）。 */
const ALLOWED_TAGS = new Set([
  'svg',
  'g',
  'path',
  'rect',
  'circle',
  'ellipse',
  'line',
  'polyline',
  'polygon',
  'text',
  'tspan',
  'defs',
  'marker',
  'lineargradient',
  'radialgradient',
  'stop',
  'clippath',
  'mask',
  'pattern',
  'symbol',
  'use',
  'switch',
  'title',
  'desc',
  'style',
])

/** 允许保留的属性（小写比较）。 */
const ALLOWED_ATTRS = new Set([
  'id',
  'class',
  'style',
  'transform',
  'viewbox',
  'preserveaspectratio',
  'xmlns',
  'xmlns:xlink',
  'xml:space',
  'x',
  'y',
  'x1',
  'y1',
  'x2',
  'y2',
  'cx',
  'cy',
  'r',
  'rx',
  'ry',
  'width',
  'height',
  'd',
  'points',
  'pathlength',
  'fill',
  'fill-opacity',
  'fill-rule',
  'stroke',
  'stroke-width',
  'stroke-linecap',
  'stroke-linejoin',
  'stroke-dasharray',
  'stroke-dashoffset',
  'stroke-opacity',
  'stroke-miterlimit',
  'opacity',
  'color',
  'paint-order',
  'font-family',
  'font-size',
  'font-weight',
  'font-style',
  'letter-spacing',
  'text-anchor',
  'dominant-baseline',
  'alignment-baseline',
  'baseline-shift',
  'textlength',
  'dx',
  'dy',
  'rotate',
  'marker-start',
  'marker-mid',
  'marker-end',
  'markerwidth',
  'markerheight',
  'markerunits',
  'refx',
  'refy',
  'orient',
  'gradientunits',
  'gradienttransform',
  'spreadmethod',
  'offset',
  'stop-color',
  'stop-opacity',
  'clip-path',
  'clip-rule',
  'clippathunits',
  'mask',
  'maskunits',
  'maskcontentunits',
  'patternunits',
  'patterncontentunits',
  'patterntransform',
  'visibility',
  'display',
  'overflow',
  'vector-effect',
  'shape-rendering',
  'text-rendering',
  'role',
  'aria-label',
  'aria-hidden',
  'type',
  'href',
  'xlink:href',
])

/** 只允许指向文档内片段的引用属性。 */
const FRAGMENT_ONLY_ATTRS = new Set(['href', 'xlink:href'])

/** 单个 SVG 块的体积上限，防止超大输入拖垮渲染。 */
const MAX_LENGTH = 200_000

const SVG_NS = 'http://www.w3.org/2000/svg'

const PENDING_HTML = '<div class="svg-block svg-block-pending">流程图生成中…</div>'

/** 转义 HTML 文本与属性值。 */
function escapeHtml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

/**
 * 净化 CSS 文本。
 *
 * <p>去掉 {@code @import}、{@code expression()}、{@code behavior} 以及指向外部地址的
 * {@code url()}，只保留 {@code url(#id)} 这类文档内引用。</p>
 */
export function sanitizeCss(css: string): string {
  return css
    .replace(/\/\*[\s\S]*?\*\//g, '')
    .replace(/@import[^;]*;?/gi, '')
    .replace(/expression\s*\((?:[^()]|\([^()]*\))*\)/gi, 'none')
    .replace(/-moz-binding\s*:[^;]*/gi, '')
    .replace(/behavior\s*:[^;]*/gi, '')
    .replace(/javascript\s*:/gi, '')
    .replace(/url\(\s*(['"]?)([^)'"]*)\1\s*\)/gi, (_match, _quote, target: string) =>
      target.startsWith('#') ? `url(${target})` : 'none',
    )
}

/** 递归净化一棵子树；返回被保留的节点数量。 */
function sanitizeNode(node: Node, isRoot: boolean): boolean {
  // 注释与处理指令一律丢弃。
  if (node.nodeType === 8 || node.nodeType === 7) {
    return false
  }
  if (node.nodeType === 3) {
    return true
  }
  if (node.nodeType !== 1) {
    return false
  }

  const element = node as Element
  const tag = element.localName.toLowerCase()
  if (!ALLOWED_TAGS.has(tag)) {
    return false
  }

  const attrs = Array.from(element.attributes)
  for (const attr of attrs) {
    const name = attr.name.toLowerCase()
    const value = attr.value
    const allowed = ALLOWED_ATTRS.has(name) && !name.startsWith('on')
    if (!allowed) {
      element.removeAttribute(attr.name)
      continue
    }
    if (FRAGMENT_ONLY_ATTRS.has(name)) {
      if (!value.trim().startsWith('#')) {
        element.removeAttribute(attr.name)
      }
      continue
    }
    if (name === 'style') {
      element.setAttribute(attr.name, sanitizeCss(value))
    }
  }

  if (isRoot) {
    // 根节点必须声明命名空间，否则序列化后浏览器不认。
    if (!element.getAttribute('xmlns')) {
      element.setAttribute('xmlns', SVG_NS)
    }
  } else if (element.hasAttribute('xmlns')) {
    element.removeAttribute('xmlns')
  }

  if (tag === 'style') {
    element.textContent = sanitizeCss(element.textContent ?? '')
    return true
  }

  const children = Array.from(element.childNodes)
  for (const child of children) {
    if (!sanitizeNode(child, false)) {
      element.removeChild(child)
    }
  }
  return true
}

/** 解析并净化 SVG；失败时返回 null。 */
function sanitizeSvg(raw: string): { markup: string; aspect: string; title: string } | null {
  const source = raw.trim()
  if (!source || source.length > MAX_LENGTH) {
    return null
  }
  // 拒绝 DTD / 实体声明，规避实体展开类拒绝服务。
  if (/<!DOCTYPE/i.test(source) || /<!ENTITY/i.test(source)) {
    return null
  }
  if (typeof DOMParser === 'undefined' || typeof XMLSerializer === 'undefined') {
    return null
  }

  let root: Element | null = null
  try {
    const xmlDoc = new DOMParser().parseFromString(source, 'image/svg+xml')
    if (xmlDoc.getElementsByTagName('parsererror').length === 0) {
      const candidate = xmlDoc.documentElement
      if (candidate?.localName.toLowerCase() === 'svg') root = candidate
    }
  } catch {
    root = null
  }

  // 模型输出被截断、含未转义 HTML 实体或尾标签缺失时，XML 解析会失败。
  // 改用 HTML 解析器补齐未闭合标签，再走同一套白名单净化和沙箱隔离。
  if (!root) {
    try {
      const htmlDoc = new DOMParser().parseFromString(source, 'text/html')
      root = htmlDoc.querySelector('svg')
    } catch {
      root = null
    }
  }
  if (!root) {
    return null
  }
  if (!sanitizeNode(root, true)) {
    return null
  }

  // 没有 viewBox 就无法等比缩放，用 width/height 补一个；两者都没有则放弃渲染。
  let viewBox = (root.getAttribute('viewBox') ?? '').trim()
  if (!viewBox) {
    const width = Number.parseFloat(root.getAttribute('width') ?? '')
    const height = Number.parseFloat(root.getAttribute('height') ?? '')
    if (!(width > 0 && height > 0)) {
      return null
    }
    viewBox = `0 0 ${width} ${height}`
    root.setAttribute('viewBox', viewBox)
  }
  const parts = viewBox.split(/[\s,]+/).map(Number)
  if (parts.length !== 4 || !(parts[2] > 0) || !(parts[3] > 0)) {
    return null
  }
  const aspect = `${parts[2]} / ${parts[3]}`

  // 尺寸交给外层样式控制，避免固定像素宽高撑破气泡。
  root.removeAttribute('width')
  root.removeAttribute('height')

  const titleNode = root.getElementsByTagName('title')[0]
  const title = (titleNode?.textContent ?? '').trim() || '流程图'

  let markup: string
  try {
    markup = new XMLSerializer().serializeToString(root)
  } catch {
    return null
  }
  return { markup, aspect, title }
}

/** 渲染失败时退回普通代码块，保证源码仍然可见。 */
function fallbackHtml(raw: string): string {
  return (
    '<div class="svg-block svg-block-invalid">SVG 无法安全渲染，以下为原始代码</div>' +
    `<pre class="hljs"><code>${escapeHtml(raw)}</code></pre>`
  )
}

/** 把净化后的 SVG 装进隔离 iframe。 */
function frameHtml(markup: string, aspect: string, title: string, source: string): string {
  const doc =
    '<!DOCTYPE html><html lang="zh-CN"><head><meta charset="utf-8"><style>' +
    'html,body{margin:0;padding:0;background:transparent}' +
    'svg{display:block;width:100%;height:auto;max-width:100%;' +
    'font-family:-apple-system,BlinkMacSystemFont,"Segoe UI","PingFang SC",' +
    '"Hiragino Sans GB","Microsoft YaHei",sans-serif}' +
    `</style></head><body>${markup}</body></html>`
  return (
    '<div class="sandbox-block svg-block" data-block-kind="svg" ' +
    `data-block-title="${escapeHtml(title)}">` +
    buildSandboxToolbar('svg') +
    `<iframe class="svg-frame" sandbox="" title="${escapeHtml(title)}" ` +
    `style="aspect-ratio:${aspect}" srcdoc="${escapeHtml(doc)}"></iframe>` +
    `<template class="block-source">${escapeHtml(source)}</template>` +
    '</div>'
  )
}

/**
 * 渲染一个 ```svg 围栏块。
 *
 * @param raw 围栏内的原始文本
 * @param streaming 是否处于流式输出中；为 true 时只返回占位块
 */
export function renderSvgBlock(raw: string, streaming = false): string {
  if (streaming) {
    return PENDING_HTML
  }
  const cleaned = sanitizeSvg(raw)
  if (!cleaned) {
    return fallbackHtml(raw)
  }
  return frameHtml(cleaned.markup, cleaned.aspect, cleaned.title, raw)
}

/** 判断围栏语言标记是否为 svg。 */
export function isSvgLang(info: string): boolean {
  const lang = info.trim().split(/\s+/)[0]?.toLowerCase() ?? ''
  return lang === 'svg'
}
