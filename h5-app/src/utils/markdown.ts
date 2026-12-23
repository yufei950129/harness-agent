import MarkdownIt from 'markdown-it'
import hljs from 'highlight.js/lib/core'
import bash from 'highlight.js/lib/languages/bash'
import java from 'highlight.js/lib/languages/java'
import javascript from 'highlight.js/lib/languages/javascript'
import json from 'highlight.js/lib/languages/json'
import markdown from 'highlight.js/lib/languages/markdown'
import python from 'highlight.js/lib/languages/python'
import sql from 'highlight.js/lib/languages/sql'
import typescript from 'highlight.js/lib/languages/typescript'
import xml from 'highlight.js/lib/languages/xml'
import yaml from 'highlight.js/lib/languages/yaml'
import { isSvgLang, renderSvgBlock } from './svgBlock'
import { isHtmlLang, isWidgetLang, renderHtmlBlock, renderWidgetBlock } from './htmlBlock'
import 'highlight.js/styles/github.css'

hljs.registerLanguage('bash', bash)
hljs.registerLanguage('shell', bash)
hljs.registerLanguage('java', java)
hljs.registerLanguage('javascript', javascript)
hljs.registerLanguage('typescript', typescript)
hljs.registerLanguage('json', json)
hljs.registerLanguage('markdown', markdown)
hljs.registerLanguage('python', python)
hljs.registerLanguage('sql', sql)
hljs.registerLanguage('xml', xml)
hljs.registerLanguage('html', xml)
hljs.registerLanguage('yaml', yaml)

function highlight(code: string, lang: string): string {
  if (lang && hljs.getLanguage(lang)) {
    try {
      return `<pre class="hljs"><code>${hljs.highlight(code, {
        language: lang,
        ignoreIllegals: true,
      }).value}</code></pre>`
    } catch {
      // fall through to escaped plain code
    }
  }
  const escaped = code.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
  return `<pre class="hljs"><code>${escaped}</code></pre>`
}

const md = new MarkdownIt({
  html: false, // 禁止原始 HTML，避免注入
  linkify: true,
  breaks: true,
  highlight,
})

/**
 * 渲染期间是否处于流式输出。
 *
 * <p>markdown-it 的 highlight 回调拿不到 env，只能用模块级标记传递。
 * 渲染是同步的，renderMarkdown 返回前不会被其它调用穿插。</p>
 */
let renderingStreaming = false

const defaultFence = md.renderer.rules.fence

// ```svg / ```html / ```widget 围栏不走代码高亮，交给各自的渲染器做净化与隔离渲染。
md.renderer.rules.fence = (tokens, idx, options, env, self) => {
  const token = tokens[idx]
  const info = token.info ?? ''
  if (isSvgLang(info)) {
    return renderSvgBlock(token.content, renderingStreaming)
  }
  if (isWidgetLang(info)) {
    return renderWidgetBlock(token.content, renderingStreaming)
  }
  if (isHtmlLang(info)) {
    return renderHtmlBlock(token.content, renderingStreaming)
  }
  if (defaultFence) {
    return defaultFence.call(self, tokens, idx, options, env, self)
  }
  return self.renderToken(tokens, idx, options)
}

export interface RenderMarkdownOptions {
  /** 流式输出中：可视化围栏只出占位块，避免残缺标记与 iframe 反复重建。 */
  streaming?: boolean
}

/**
 * 渲染结果缓存。
 *
 * <p>{@code v-html} 绑的是函数调用，组件每次重渲染都会重新求值。而可视化块里的
 * iframe id 由 {@code newId()} 随机生成，同一段内容两次渲染得到的 HTML 字符串不同，
 * Vue 就会判定需要更新 → iframe 被销毁重建 → 3D 场景重新加载（期间一片空白）。
 * 按原文缓存后，同一段内容永远返回同一个字符串，Vue 比对相等便不再动 DOM。</p>
 */
const renderCache = new Map<string, string>()
const RENDER_CACHE_LIMIT = 100

export function renderMarkdown(text: string, options?: RenderMarkdownOptions): string {
  if (!text) return ''
  const streaming = options?.streaming === true

  // 流式内容每帧都在变，缓存没有意义，只缓存已定稿的内容。
  if (!streaming) {
    const cached = renderCache.get(text)
    if (cached !== undefined) {
      // 命中后移到队尾，维持 LRU 顺序。
      renderCache.delete(text)
      renderCache.set(text, cached)
      return cached
    }
  }

  renderingStreaming = streaming
  try {
    const html = md.render(text)
    if (!streaming) {
      renderCache.set(text, html)
      if (renderCache.size > RENDER_CACHE_LIMIT) {
        const oldest = renderCache.keys().next().value
        if (oldest !== undefined) renderCache.delete(oldest)
      }
    }
    return html
  } finally {
    renderingStreaming = false
  }
}
