package com.harness.agent.voice;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 将语音识别异常转换为稳定的中文 JSON，不向客户端暴露内部地址或堆栈。 */
@RestControllerAdvice(basePackages = "com.harness.agent.voice")
public class VoiceExceptionHandler {

    @ExceptionHandler(VoiceException.class)
    public ResponseEntity<Map<String, String>> handle(VoiceException error) {
        String message = error.getMessage();
        return ResponseEntity.status(error.status())
                .body(Map.of("message", message == null ? "语音识别失败" : message));
    }
}
