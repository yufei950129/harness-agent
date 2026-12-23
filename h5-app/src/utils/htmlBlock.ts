/**
 * ```html / ```widget 围栏代码块渲染。
 *
 * <p>与 SVG 不同，HTML + JS 无法靠白名单净化保证安全：`<script>` 里可以写任意代码。
 * 因此这里的安全边界是**沙箱隔离**而不是内容过滤：</p>
 *
 * <ul>
 *   <li>{@code sandbox="allow-scripts"} —— 注意绝不能同时给 {@code allow-same-origin}，
 *       否则 iframe 能直接操作父页面 DOM、读宿主 localStorage，沙箱等于没开；</li>
 *   <li>不给 {@code allow-top-navigation} / {@code allow-popups} / {@code allow-forms} /
 *       {@code allow-modals}，避免劫持跳转与弹窗钓鱼；</li>
 *   <li>srcdoc 内注入 CSP，{@code connect-src 'none'} 阻断把内容外发到第三方。</li>
 * </ul>
 *
 * <p>两种围栏的区别：</p>
 * <ul>
 *   <li>{@code html} —— 纯静态展示。递归剥离 script / iframe / on* / javascript: 等，
 *       只留结构与样式，适合 CSS 动画、排版类输出；</li>
 *   <li>{@code widget} —— 允许脚本，用于 Canvas / WebGL / Three.js / 真实点击交互。</li>
 * </ul>
 *
 * <p>高度自适应：iframe 处于 opaque origin，父页面读不到内容高度，
 * 由注入的脚本用 ResizeObserver 上报 {@code postMessage}，父页面按 event.source 校验后设置高度。</p>
 */

/** 单块体积上限。widget 通常比 SVG 长一个量级，这里放宽。 */
const MAX_LENGTH = 400_000

/** iframe 高度上报消息的字段名。 */
export const HEIGHT_MESSAGE_KEY = '__wbHeight'
/** 父页面向沙箱内容同步全屏状态的字段名。 */
export const FULLSCREEN_MESSAGE_KEY = '__wbFullscreen'

/** 允许 widget 从这些源加载模块（Three.js 等）。esm.sh 实测可用性最好。 */
const CDN_SCRIPT_SRC = 'https://esm.sh https://cdn.jsdelivr.net https://unpkg.com'

const PENDING_WIDGET = '<div class="svg-block svg-block-pending">生成可交互内容…</div>'

function escapeHtml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

function escapeAttr(value: string): string {
  return value.replace(/&/g, '&amp;').replace(/"/g, '&quot;')
}

function newId(): string {
  return `wb${Date.now().toString(36)}${Math.random().toString(36).slice(2, 7)}`
}

/** 递归剥离可执行内容，只保留结构与样式。 */
function scrubDocument(doc: Document): void {
  const killTags = ['script', 'iframe', 'object', 'embed', 'base', 'form', 'link', 'noscript']
  for (const tag of killTags) {
    for (const node of Array.from(doc.getElementsByTagName(tag))) {
      node.remove()
    }
  }

  // <meta http-equiv="refresh"> 能把整页跳走。
  for (const meta of Array.from(doc.getElementsByTagName('meta'))) {
    const equiv = (meta.getAttribute('http-equiv') ?? '').toLowerCase()
    if (equiv === 'refresh' || equiv === 'set-cookie') meta.remove()
  }

  const walker = doc.createTreeWalker(doc.documentElement, NodeFilter.SHOW_ELEMENT)
  const dirty: Element[] = []
  while (walker.nextNode()) dirty.push(walker.currentNode as Element)

  for (const element of dirty) {
    for (const attr of Array.from(element.attributes)) {
      const name = attr.name.toLowerCase()
      const value = attr.value
      // 事件处理器一律去掉。
      if (name.startsWith('on')) {
        element.removeAttribute(attr.name)
        continue
      }
      // 任何可执行协议的 URL 都置空。
      if (/^\s*(javascript|vbscript|data:text\/html)/i.test(value)) {
        element.removeAttribute(attr.name)
        continue
      }
      if (name === 'style') {
        element.setAttribute(attr.name, value.replace(/expression\s*\(/gi, 'none('))
      }
    }
  }
}

/** 组装成完整文档，并在 head 注入 CSP、在 body 末尾注入高度上报脚本。 */
function buildDocument(options: {
  inner: string
  head: string
  tail: string
  baseStyle: string
}): string {
  const { inner, head, tail, baseStyle } = options
  const headBlock = `${head}<style>${baseStyle}</style>`

  if (/<html[\s>]/i.test(inner)) {
    let doc = inner
    if (/<head[\s>]/i.test(doc)) {
      doc = doc.replace(/<head([^>]*)>/i, `<head$1>${headBlock}`)
    } else {
      doc = doc.replace(/<html([^>]*)>/i, `<html$1><head>${headBlock}</head>`)
    }
    if (/<\/body>/i.test(doc)) {
      return doc.replace(/<\/body>/i, `${tail}</body>`)
    }
    return doc.replace(/<\/html>/i, `${tail}</html>`)
  }

  return `<!DOCTYPE html><html lang="zh-CN"><head><meta charset="utf-8">${headBlock}</head><body>${inner}${tail}</body></html>`
}

/**
 * 高度上报脚本：内容尺寸变化时通知父页面调整 iframe 高度。
 *
 * <p>除了高度还上报 {@code overflow} 标志。原因是有些内容用
 * {@code height:100%} 做满屏布局，此时测量值恒等于 iframe 当前高度（自锁），
 * 光看高度无法判断「内容正好铺满」还是「内容被裁掉了」。有 overflow 标志时，
 * 父页面就能知道该继续加高。</p>
 */
function heightScript(id: string): string {
  return `<script>(function(){var ID=${JSON.stringify(id)};var last=-1;var timer=0;var reports=0;
function measure(){
  var b=document.body;if(!b)return 0;
  // 不能只用 documentElement.scrollHeight：内容不足一屏时它返回视口高度。
  var cs=getComputedStyle(b);
  var max=Math.max(b.scrollHeight||0,b.offsetHeight||0);
  var padBottom=parseFloat(cs.paddingBottom)||0;
  var marginBottom=parseFloat(cs.marginBottom)||0;
  var kids=b.children;
  for(var i=0;i<kids.length;i++){
    var r=kids[i].getBoundingClientRect();
    if(r.height>0){max=Math.max(max,r.bottom+padBottom+marginBottom);}
  }
  return Math.ceil(max);
}
/**
 * 被裁掉的像素数。
 * overflow:hidden 的容器 scrollHeight 仍含被裁内容，据此能算出还差多少高度。
 * 这个函数比较重（要读 computedStyle），只在怀疑被裁时才调用，且限制遍历数量。
 */
function clipped(){
  var worst=0,checked=0;
  var all=document.body.getElementsByTagName('*');
  for(var i=0;i<all.length&&checked<200;i++){
    var el=all[i];
    var over=el.scrollHeight-el.clientHeight;
    if(over<=worst+1)continue;
    checked++;
    var oy=getComputedStyle(el).overflowY;
    if(oy!=='visible'&&oy!=='clip')worst=over;
  }
  var dh=document.documentElement,b=document.body;
  var docOver=Math.max(
    dh?dh.scrollHeight-dh.clientHeight:0,
    b?b.scrollHeight-b.clientHeight:0
  );
  return Math.max(worst,docOver);
}
function report(){
  // 兜底：避免与 ResizeObserver 形成无限来回。
  if(reports++>20)return;
  var natural=measure();
  if(!(natural>0)||natural>=8000)return;
  var cur=window.innerHeight;
  var need=natural;
  // 只有「自然高度≈当前高度」才可能是被裁（否则直接按自然高度设）。
  if(Math.abs(natural-cur)<=2){
    var over=clipped();
    if(over>2)need=Math.min(cur+over,8000);
  }
  if(need===last)return;
  last=need;
  parent.postMessage({__wbHeight:ID,height:Math.ceil(need),overflow:need>cur+2},"*");
}
// 尺寸剧烈变化（进出全屏）时布局会经过多个中间态，防抖只取稳定后的结果。
function schedule(){clearTimeout(timer);timer=setTimeout(report,150);}
window.addEventListener("load",report);
window.addEventListener("resize",schedule);
document.addEventListener("DOMContentLoaded",report);
window.addEventListener("message",function(e){
  var d=e.data;
  if(!d||typeof d.__wbFullscreen!=="boolean")return;
  document.documentElement.classList.toggle("wb-fullscreen",d.__wbFullscreen);
  schedule();
  setTimeout(report,80);
});
if(window.ResizeObserver){try{new ResizeObserver(schedule).observe(document.body);}catch(e){}}
[40,200,600,1500,3000].forEach(function(t){setTimeout(report,t);});report();})();</script>`
}

/**
 * 加载失败兜底：CDN 不可达或脚本抛错时，在页面顶部插一条提示，
 * 避免用户只看到一片空白 / 黑屏却不知道原因。
 */
function errorScript(): string {
  return `<script>(function(){var shown=false;
function warn(msg){if(shown)return;shown=true;
try{var el=document.createElement("div");
el.setAttribute("style","margin:8px;padding:10px 12px;border-radius:6px;background:#ffebe9;color:#cf222e;font:13px/1.6 -apple-system,BlinkMacSystemFont,'Segoe UI','PingFang SC',sans-serif");
el.textContent=msg;document.body.insertBefore(el,document.body.firstChild);}catch(e){}}
window.addEventListener("error",function(ev){
var t=ev&&ev.target;
if(t&&t.tagName==="SCRIPT"){warn("依赖加载失败：无法访问 "+((t.src||"").split("/")[2]||"CDN")+"，请检查网络后点「重新运行」。");}
},true);
window.addEventListener("unhandledrejection",function(ev){
var s=String(ev&&ev.reason&&ev.reason.message||ev&&ev.reason||"");
if(/import|module|fetch|network|Failed to/i.test(s)){warn("依赖加载失败：无法访问外部 CDN，请检查网络后点「重新运行」。");}
});})();</script>`
}

/**
 * 注入到每个沙箱文档的基础样式。
 *
 * <p>注意**不要**强制 {@code html,body{height:auto}}：很多输出用「flex:1 撑满」
 * 做布局（例如 3D 舞台 + 底部控件），一旦把高度改成 auto，{@code flex:1} 的元素
 * 会塌成 0 高，整块变成空白。高度交由上报协议协商，样式层不动。</p>
 */
const BASE_STYLE =
  'html,body{margin:0;padding:0;width:100%;min-width:0;background:transparent}' +
  // 模型生成的 widget 常用固定 max-width 做阅读栏；宽屏/全屏时应使用可用空间。
  '@media (min-width:900px){body>*{max-width:none!important}}' +
  'html.wb-fullscreen,html.wb-fullscreen body{width:100%;min-height:100%}' +
  'html.wb-fullscreen body *{max-width:none!important}' +
  'body{font-family:-apple-system,BlinkMacSystemFont,"Segoe UI","PingFang SC",' +
  '"Hiragino Sans GB","Microsoft YaHei",sans-serif;color:#24292f}' +
  '*{box-sizing:border-box}' +
  // 默认滚动条太粗，在窄卡片里像一道边框；压到 6px 并做得很淡。
  'html{scrollbar-width:thin;scrollbar-color:rgba(31,35,41,.16) transparent}' +
  '::-webkit-scrollbar{width:6px;height:6px}' +
  '::-webkit-scrollbar-track{background:transparent}' +
  '::-webkit-scrollbar-thumb{background:rgba(31,35,41,.14);border-radius:3px}' +
  '::-webkit-scrollbar-thumb:hover{background:rgba(31,35,41,.26)}' +
  '::-webkit-scrollbar-corner{background:transparent}'

interface FrameResult {
  markup: string
  id: string
  title: string
  source: string
}

const ICON_ADD_TO_CHAT =
  '<svg width="15" height="15" viewBox="0 0 16 16" fill="none" aria-hidden="true" focusable="false">' +
  '<path d="M3 3.25h10a1 1 0 0 1 1 1v7.5a1 1 0 0 1-1 1H7l-3 2v-2H3a1 1 0 0 1-1-1v-7.5a1 1 0 0 1 1-1Z" ' +
  'stroke="currentColor" stroke-width="1.25" stroke-linejoin="round"/>' +
  '<path d="M8 5.25v4.5M5.75 7.5h4.5" stroke="currentColor" stroke-width="1.25" stroke-linecap="round"/></svg>'

const ICON_DOWNLOAD =
  '<svg width="15" height="15" viewBox="0 0 16 16" fill="none" aria-hidden="true" focusable="false">' +
  '<path d="M8 2.5v7M5.4 7.2 8 9.8l2.6-2.6M3 12.5h10" ' +
  'stroke="currentColor" stroke-width="1.35" stroke-linecap="round" stroke-linejoin="round"/></svg>'

const ICON_RELOAD =
  '<svg width="15" height="15" viewBox="0 0 16 16" fill="none" aria-hidden="true" focusable="false">' +
  '<path d="M12.8 6.1A5.2 5.2 0 1 0 13 9.8M12.8 2.8v3.4H9.4" ' +
  'stroke="currentColor" stroke-width="1.35" stroke-linecap="round" stroke-linejoin="round"/></svg>'

/** 全屏按钮图标：进入 / 退出两套，由 .is-fullscreen 状态用 CSS 切换显示。 */
const ICON_ENTER_FULLSCREEN =
  '<svg class="fs-enter" width="17" height="17" viewBox="0 0 16 16" fill="none" aria-hidden="true" focusable="false">' +
  '<path d="M9.6 2.6h3.8v3.8M13.4 2.6 8.6 7.4M6.4 13.4H2.6V9.6M2.6 13.4 7.4 8.6" ' +
  'stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>'

const ICON_EXIT_FULLSCREEN =
  '<svg class="fs-exit" width="17" height="17" viewBox="0 0 16 16" fill="none" aria-hidden="true" focusable="false">' +
  '<path d="M2.6 7.4h4.8V2.6M7.4 7.4 2.6 2.6M13.4 8.6H8.6v4.8M8.6 8.6l4.8 4.8" ' +
  'stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/></svg>'

/** 内容块右上角的悬浮操作条。 */
export function buildSandboxToolbar(kind: 'html' | 'widget' | 'svg'): string {
  const downloadLabel = kind === 'svg' ? '下载 SVG' : '下载 HTML'
  return (
    '<div class="block-bar">' +
    '<span class="block-tools">' +
    '<button class="block-btn block-action-btn" type="button" data-block-add aria-label="添加到对话" title="添加到对话">' +
    ICON_ADD_TO_CHAT +
    '</button>' +
    `<button class="block-btn block-action-btn" type="button" data-block-download aria-label="下载" title="${downloadLabel}">` +
    ICON_DOWNLOAD +
    '</button>' +
    (kind === 'widget'
      ? '<button class="block-btn" type="button" data-widget-reload aria-label="重新运行" title="重新运行">' +
        ICON_RELOAD +
        '</button>'
      : '') +
    '<button class="block-btn block-fs-btn" type="button" data-block-fullscreen aria-label="放大" title="放大 / 还原">' +
    ICON_ENTER_FULLSCREEN +
    ICON_EXIT_FULLSCREEN +
    '</button>' +
    '</span>' +
    '</div>'
  )
}

/** 组装带外框的 iframe HTML。 */
function frameHtml(result: FrameResult, kind: 'html' | 'widget'): string {
  const doc = escapeAttr(result.markup)
  return (
    `<div class="sandbox-block ${kind}-block" data-block-kind="${kind}" ` +
    `data-block-title="${escapeAttr(result.title)}" style="width:100%;max-width:100%;min-width:0">` +
    buildSandboxToolbar(kind) +
    `<iframe class="sandbox-frame" sandbox="allow-scripts" width="100%" ` +
    `style="width:100%;min-width:100%;display:block" data-wb-id="${result.id}" ` +
    `title="${escapeHtml(result.title)}" loading="lazy" srcdoc="${doc}"></iframe>` +
    `<template class="block-source">${escapeHtml(result.source)}</template>` +
    '</div>'
  )
}

/** 渲染失败时退回普通代码块，保证源码仍然可见。 */
function fallbackHtml(raw: string, reason: string): string {
  return (
    `<div class="svg-block svg-block-invalid">${escapeHtml(reason)}，以下为原始代码</div>` +
    `<pre class="hljs"><code>${escapeHtml(raw)}</code></pre>`
  )
}

/** 从文档里取一个可读的标题。 */
function docTitle(doc: Document, fallback: string): string {
  const t = (doc.querySelector('title')?.textContent ?? '').trim()
  return t || fallback
}

/**
 * 渲染静态 HTML：剥离脚本后隔离渲染。
 *
 * @param raw 围栏内原始文本
 * @param streaming 流式输出中只返回占位块（半截 HTML 会立刻执行并报错）
 */
export function renderHtmlBlock(raw: string, streaming = false): string {
  if (streaming) {
    return PENDING_WIDGET
  }
  const source = raw.trim()
  if (!source || source.length > MAX_LENGTH) {
    return fallbackHtml(raw, 'HTML 内容为空或过大')
  }
  if (typeof DOMParser === 'undefined') {
    return fallbackHtml(raw, '当前环境不支持解析 HTML')
  }

  let doc: Document
  try {
    doc = new DOMParser().parseFromString(source, 'text/html')
  } catch {
    return fallbackHtml(raw, 'HTML 解析失败')
  }

  scrubDocument(doc)

  const inner = doc.body?.innerHTML ?? ''
  if (!inner.trim() && !doc.head?.innerHTML.trim()) {
    return fallbackHtml(raw, 'HTML 内容为空')
  }

  const id = newId()
  const csp =
    '<meta http-equiv="Content-Security-Policy" content="' +
    "default-src 'none'; " +
    "style-src 'unsafe-inline'; " +
    "img-src data: blob:; " +
    "font-src data:; " +
    "script-src 'unsafe-inline'; " +
    "media-src data: blob:; " +
    'connect-src \'none\'">'

  const markup = buildDocument({
    inner: (doc.head?.innerHTML ?? '') + inner,
    head: '<meta charset="utf-8">' + csp,
    tail: heightScript(id),
    baseStyle: BASE_STYLE,
  })

  return frameHtml(
    { markup, id, title: docTitle(doc, 'HTML 内容'), source: raw },
    'html',
  )
}

/**
 * 渲染可执行 widget：保留脚本，走沙箱 + CSP。
 *
 * <p>这里不做标签净化——脚本可以创建任意 DOM，净化 HTML 没有意义。
 * 安全完全由 sandbox（无 allow-same-origin）与 CSP 保证。</p>
 */
export function renderWidgetBlock(raw: string, streaming = false): string {
  if (streaming) {
    return PENDING_WIDGET
  }
  const source = raw.trim()
  if (!source) {
    return fallbackHtml(raw, '可交互内容为空')
  }
  if (source.length > MAX_LENGTH) {
    return fallbackHtml(raw, '可交互内容过大')
  }

  const id = newId()
  // 'unsafe-eval' 是部分 3D/物理库需要的；connect-src 保持 none，防止数据外发。
  const csp =
    '<meta http-equiv="Content-Security-Policy" content="' +
    "default-src 'none'; " +
    "style-src 'unsafe-inline'; " +
    `script-src 'unsafe-inline' 'unsafe-eval' ${CDN_SCRIPT_SRC}; ` +
    "img-src data: blob:; " +
    "font-src data:; " +
    "media-src data: blob:; " +
    'connect-src \'none\'">'

  let title = '可交互内容'
  if (typeof DOMParser !== 'undefined') {
    try {
      const probe = new DOMParser().parseFromString(source, 'text/html')
      title = docTitle(probe, title)
    } catch {
      // 标题取不到不影响渲染
    }
  }

  const markup = buildDocument({
    inner: source,
    head: '<meta charset="utf-8">' + csp,
    tail: heightScript(id) + errorScript(),
    baseStyle: BASE_STYLE,
  })

  return frameHtml({ markup, id, title, source: raw }, 'widget')
}

/** 围栏语言判定。 */
export function isHtmlLang(info: string): boolean {
  const lang = info.trim().split(/\s+/)[0]?.toLowerCase() ?? ''
  return lang === 'html'
}

export function isWidgetLang(info: string): boolean {
  const lang = info.trim().split(/\s+/)[0]?.toLowerCase() ?? ''
  return lang === 'widget' || lang === 'interactive' || lang === '3d'
}
