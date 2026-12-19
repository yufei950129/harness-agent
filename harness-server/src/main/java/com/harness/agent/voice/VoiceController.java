package com.harness.agent.voice;

import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 浏览器语音输入转写接口。 */
@RestController
@RequestMapping("/api/voice")
public class VoiceController {

    private final VoiceService voice;

    public VoiceController(VoiceService voice) {
        this.voice = voice;
    }

    /** 接收浏览器录制的 WAV 并返回 Fun-ASR-Nano 转写文本。 */
    @PostMapping(
            value = "/transcriptions",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("@ss.hasPermi('chat:voice:transcribe')")
    public FunAsrNanoClient.TranscriptionResult transcribe(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "language", required = false, defaultValue = "zh") String language) {
        return voice.transcribe(file, language);
    }
}
