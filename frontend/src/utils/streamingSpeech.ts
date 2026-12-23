/** 把流式 Markdown 切成适合立即送入 TTS 的短句。 */
export function markdownToSpeech(markdown: string): string {
  return markdown
    .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
    .replace(/\[([^\]]+)\]\([^)]*\)/g, '$1')
    .replace(/<br\s*\/?>/gi, '，')
    .replace(/<[^>]+>/g, ' ')
    .replace(/^\s*\|?[\s:|-]+\|?\s*$/gm, ' ')
    .replace(/^\s*\d+[.)、]\s+/gm, '')
    .replace(/^\s*[-+]\s+/gm, '')
    .replace(/\r?\n+/g, '，')
    .replace(/\|+/g, '，')
    .replace(/[#>*_`~]/g, ' ')
    .replace(/[\p{Extended_Pictographic}\uFE0F\u200D]/gu, ' ')
    .replace(/\s+/g, ' ')
    .replace(/\s*，\s*/g, '，')
    .replace(/，{2,}/g, '，')
    .replace(/^，+/g, '')
    .trim()
}

/** 流式语音切句器：忽略代码围栏，优先在句号/问号/换行处切分。 */
export class StreamingSpeechChunker {
  private raw = ''
  private speakable = ''
  private inCodeFence = false
  private emittedChunks = 0
  private readonly onChunk: (text: string) => void

  constructor(onChunk: (text: string) => void) {
    this.onChunk = onChunk
  }

  feed(delta: string): void {
    if (!delta) return
    this.raw += delta
    this.drain(false)
  }

  finish(): void {
    this.drain(true)
    if (this.inCodeFence) {
      this.raw = ''
      return
    }
    this.flush(true)
  }

  private drain(final: boolean): void {
    let speakable = ''
    while (this.raw.length) {
      const marker = this.raw.indexOf('```')
      if (this.inCodeFence) {
        if (marker === -1) {
          if (!final) this.raw = this.raw.slice(-2)
          else this.raw = ''
          break
        }
        this.raw = this.raw.slice(marker + 3)
        this.inCodeFence = false
        continue
      }
      if (marker === -1) {
        if (!final && /`{1,2}$/.test(this.raw)) {
          const keep = this.raw.match(/`{1,2}$/)?.[0] || ''
          speakable += this.raw.slice(0, this.raw.length - keep.length)
          this.raw = keep
        } else {
          speakable += this.raw
          this.raw = ''
        }
        break
      }
      speakable += this.raw.slice(0, marker)
      this.raw = this.raw.slice(marker + 3)
      this.inCodeFence = true
      // 跳过围栏后的语言标记，直到正文或闭合围栏。
      this.raw = this.raw.replace(/^[A-Za-z0-9_+-]*\r?\n?/, '')
    }
    if (speakable) this.speakable += speakable
    this.flush(final)
  }

  private flush(final: boolean): void {
    while (this.speakable.length) {
      const sentenceEnd = this.nextBoundary()
      // 首段可在较短的完整分句处提前开播；后续只在较长分句处断开，避免频繁重置语气。
      const clauseMinChars = this.emittedChunks === 0 ? 8 : 48
      const clauseEnd = final ? -1 : this.nextClauseBoundary(clauseMinChars)
      const cut =
        sentenceEnd < 0
          ? clauseEnd
          : clauseEnd < 0
            ? sentenceEnd
            : Math.min(sentenceEnd, clauseEnd)
      if (cut < 0) break
      this.emit(this.speakable.slice(0, cut + 1))
      this.speakable = this.speakable.slice(cut + 1)
    }
    if (final && this.speakable.trim()) {
      this.emit(this.speakable, true)
      this.speakable = ''
    } else if (!final && markdownToSpeech(this.speakable).length >= 160) {
      // 极少数没有任何标点的长输出才兜底切分，正常中文句子不会走到这里。
      const window = this.speakable.slice(0, 176)
      const space = window.lastIndexOf(' ')
      const cut = space >= 96 ? space + 1 : 160
      this.emit(this.speakable.slice(0, cut))
      this.speakable = this.speakable.slice(cut)
    }
  }

  private nextBoundary(): number {
    if (!this.speakable.length) return -1
    const limit = this.speakable.length
    for (let index = 0; index < limit; index += 1) {
      const char = this.speakable[index]
      if ('。！？!?；;'.includes(char)) return index
    }
    return -1
  }

  /** 只在逗号、顿号、冒号等自然停顿处切分，绝不按字数拆开中文短语。 */
  private nextClauseBoundary(minVisibleChars: number): number {
    const limit = this.speakable.length
    for (let index = 0; index < limit; index += 1) {
      const char = this.speakable[index]
      if (
        '，,、：:|\n'.includes(char) &&
        markdownToSpeech(this.speakable.slice(0, index)).length >= minVisibleChars
      ) {
        return index
      }
    }
    return -1
  }

  private emit(raw: string, final = false): void {
    let text = markdownToSpeech(raw)
    if (final) text = text.replace(/[，、：:]+$/, '')
    if (text) {
      this.emittedChunks += 1
      this.onChunk(text)
    }
  }
}
