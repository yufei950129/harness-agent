class VoiceRecorderProcessor extends AudioWorkletProcessor {
  constructor() {
    super()
    this.buffer = new Float32Array(2048)
    this.offset = 0
  }

  process(inputs) {
    const channel = inputs[0] && inputs[0][0]
    if (!channel || !channel.length) return true
    let read = 0
    while (read < channel.length) {
      const take = Math.min(this.buffer.length - this.offset, channel.length - read)
      this.buffer.set(channel.subarray(read, read + take), this.offset)
      this.offset += take
      read += take
      if (this.offset >= this.buffer.length) {
        this.port.postMessage(this.buffer.slice(0, this.offset))
        this.offset = 0
      }
    }
    return true
  }
}

registerProcessor('harness-voice-recorder', VoiceRecorderProcessor)
