package com.harness.agent.collabora;

import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 将 Collabora/WOPI 异常转换为稳定 JSON，不向后端日志或前端暴露文件内容。 */
@RestControllerAdvice(basePackages = "com.harness.agent.collabora")
public class WopiExceptionHandler {

    @ExceptionHandler(WopiException.class)
    public ResponseEntity<Map<String, String>> handle(WopiException error) {
        return ResponseEntity.status(error.status())
                .body(Map.of("error", error.getMessage() == null ? "wopi_error" : error.getMessage()));
    }
}
