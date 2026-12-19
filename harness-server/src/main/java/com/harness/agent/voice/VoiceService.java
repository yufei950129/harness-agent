package com.harness.agent.voice;

import com.harness.agent.config.VoiceProperties;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/** 校验浏览器上传的语音录音并转发给 Fun-ASR-Nano。 */
@Service
public class VoiceService {

    private static final Set<String> SUPPORTED_LANGUAGES = Set.of("zh", "en", "ja");

    private final VoiceProperties properties;
    private final FunAsrNanoClient client;

    public VoiceService(VoiceProperties properties, FunAsrNanoClient client) {
        this.properties = properties;
        this.client = client;
    }

    /** 校验 WAV 录音并调用本地模型转写。 */
    public FunAsrNanoClient.TranscriptionResult transcribe(MultipartFile file, String language) {
        if (!properties.isEnabled()) {
            throw new VoiceException(HttpStatus.SERVICE_UNAVAILABLE, "语音识别服务未启用");
        }
        if (file == null || file.isEmpty()) {
            throw new VoiceException(HttpStatus.BAD_REQUEST, "录音文件不能为空");
        }
        if (file.getSize() > properties.getMaxAudioBytes()) {
            throw new VoiceException(HttpStatus.BAD_REQUEST, "录音文件过大，请缩短录音后重试");
        }
        String normalizedLanguage = normalizeLanguage(language);
        byte[] audio;
        try {
            audio = file.getBytes();
        } catch (IOException error) {
            throw new VoiceException(HttpStatus.BAD_REQUEST, "无法读取录音文件");
        }
        if (audio.length > properties.getMaxAudioBytes()) {
            throw new VoiceException(HttpStatus.BAD_REQUEST, "录音文件过大，请缩短录音后重试");
        }
        if (!isWav(audio)) {
            throw new VoiceException(HttpStatus.BAD_REQUEST, "仅支持 WAV 格式录音");
        }
        return client.transcribe(audio, normalizedLanguage);
    }

    private String normalizeLanguage(String language) {
        String value = language == null ? "" : language.trim().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) return "zh";
        if (!SUPPORTED_LANGUAGES.contains(value)) {
            throw new VoiceException(HttpStatus.BAD_REQUEST, "仅支持中文、英文和日文语音识别");
        }
        return value;
    }

    private boolean isWav(byte[] bytes) {
        return bytes != null
                && bytes.length >= 44
                && bytes[0] == 'R'
                && bytes[1] == 'I'
                && bytes[2] == 'F'
                && bytes[3] == 'F'
                && bytes[8] == 'W'
                && bytes[9] == 'A'
                && bytes[10] == 'V'
                && bytes[11] == 'E';
    }
}
