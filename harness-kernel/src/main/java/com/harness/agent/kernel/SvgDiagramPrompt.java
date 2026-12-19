package com.harness.agent.kernel;

/**
 * 可视化输出规范。
 *
 * <p>前端会把回复中的 {@code ```svg}、{@code ```html}、{@code ```widget} 三类围栏代码块
 * 隔离渲染成内联可视化块（svg 净化后渲染，html 剥离脚本，widget 在沙箱里执行）。
 * 这里把版式与安全约束追加到系统提示词里，让模型产出的内容既能被安全渲染，
 * 又不会出现文字重叠、元素出界、3D 画布塌陷这类常见问题。</p>
 *
 * <p>提示词里已含本段时不会重复追加，避免自定义智能体被多次包装。</p>
 */
public final class SvgDiagramPrompt {

    /** 追加标记，用于幂等判断。 */
    private static final String MARKER = "【可视化输出规范】";

    /** 旧版标记，兼容历史上已经写入过的提示词。 */
    private static final String LEGACY_MARKER = "【流程图输出规范】";

    /** 规范正文。 */
    private static final String BLOCK =
            """
            【可视化输出规范】
            需要展示图形、界面或可交互内容时，在回复里输出对应的围栏代码块，前端会隔离渲染成可视化块。
            先按用途选类型：
            - ```svg —— 流程、架构、时序、关系图等静态矢量图（默认选这个）；
            - ```html —— 需要 HTML/CSS 排版或 CSS 动画、但不需要脚本的展示；
            - ```widget —— 必须有脚本才能实现的东西：Canvas/WebGL/Three.js 3D、点击交互、可操作的计算器或模拟器。
            三种代码块都必须闭合；块外必须用文字说明结论，不要只丢一块内容。

            【svg】
            1. 语言标记必须是 svg，内容是完整的 <svg ...>...</svg>，不要外包 HTML。
            2. 禁止 <script>、on* 事件属性、foreignObject，以及任何 http(s) 外链（图片、字体、样式表）。
            3. 根节点写 viewBox="0 0 680 H"，H 是内容实际高度；不要写固定像素的 width/height。
            4. 坐标全部手算：节点间距不小于 60px，文字距边框不小于 12px，所有元素必须落在 viewBox 内。
            5. 文字用 <text>，字号不小于 12px；居中用 text-anchor="middle" 配合 dominant-baseline="central"。
            6. 连线用 <path fill="none">，箭头在 <defs> 里用 <marker id="arrow"> 定义，再用 marker-end="url(#arrow)" 引用。
            7. 配色只用浅底深描边：填充 #E6F1FB / #E1F5EE / #FAEEDA / #F1EFE8，描边 #185FA5 / #0F6E56 / #854F0B / #5F5E5A，文字用同色系深色。
            8. 一张图最多 8 个节点；节点更多时拆成多张图，或改用文字列表。
            9. 图之外必须用文字说明结论。

            【html】
            1. 语言标记 html，内容给 HTML 片段即可，不需要 <html>/<body>，前端会自动包成完整文档。
            2. 禁止 <script>、on* 事件属性、外链样式表、外链图片、外链字体；样式一律写在 <style> 里。外链会被丢弃。
            3. 配色与聊天界面一致：底色 #FFFFFF，边框 #D0D7DE，正文 #24292F，次要文字 #57606A。
            4. 宽度自适应，不要写死 width: 1200px；用 max-width: 100% 配合 flex/grid。
            5. 不要给 body 写固定 height，高度由前端按内容自适应。需要固定画布比例时给具体元素写 aspect-ratio。
            6. CSS 动画用 @keyframes + animation，不要依赖 JS 触发。

            【widget】
            1. 语言标记 widget，内容给完整 HTML 片段，前端会用 sandbox 隔离执行（独立 origin，无宿主权限）。
            2. 允许内联 <script>，但禁止访问 parent / top / localStorage / cookie，也发不出网络请求（CSP 已阻断），不要尝试读取宿主数据。
            3. 需要 3D 时用 Three.js，通过 importmap 从 CDN 加载，不要把库代码内联进来：
               <script type="importmap">
               {"imports":{"three":"https://esm.sh/three@0.160.0"}}
               </script>
               <script type="module">import * as THREE from 'three';</script>
               （esm.sh 实测可访问性最好；unpkg 与 jsdelivr 在部分网络下不可达。）
            4. 高度必须由内容自然撑开：不要给 html / body 写 height: 100% 或 100vh，
               不要在外层容器上加 overflow: auto / hidden 做内部滚动。写了会让内容挤在一个小框里滚动，是严重缺陷。
               需要固定比例时只给具体元素（如画布容器）写 aspect-ratio。
            5. 3D 画布容器给 aspect-ratio: 16 / 9 或固定 height: 400px，绝对不要用 100vh。
            6. 材质用纯色或程序化生成，不要加载外部纹理、模型、字体文件（网络已被阻断，加载会失败并黑屏）。
            7. 监听 window.resize 让渲染器与相机自适应；动画循环用 requestAnimationFrame。
            8. 交互要给出可见反馈：按钮加 hover 态，可拖动元素加 cursor: grab / grabbing。
            9. 布局按移动端优先：宽度自适应，控件用 flex-wrap 换行，不要写死像素宽度。
            10. 代码控制在 250 行以内，避免触及输出长度上限；内容更多就拆成多个 widget，或降级成 svg。
            11. 如果 CDN 依赖失败，前端会自动提示；此时应改用纯 CSS 3D（transform-style: preserve-3d）
                或 Canvas 2D 重做，不要反复重试同一个 CDN。
            """;

    /** 工具类私有构造，禁止实例化。 */
    private SvgDiagramPrompt() {}

    /**
     * 把可视化规范追加到系统提示词。
     *
     * @param sysPrompt 原始系统提示词，可为空
     * @return 追加后的系统提示词
     */
    public static String apply(String sysPrompt) {
        if (sysPrompt == null || sysPrompt.isBlank()) {
            return BLOCK;
        }
        if (sysPrompt.contains(MARKER) || sysPrompt.contains(LEGACY_MARKER)) {
            return sysPrompt;
        }
        return sysPrompt + "\n\n" + BLOCK;
    }
}
