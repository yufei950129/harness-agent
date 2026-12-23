package com.harness.agent.controller;

import com.harness.agent.digitalhuman.DigitalHumanException;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 将数字人服务异常转换为前端可读的中文 JSON 提示。 */
@RestControllerAdvice(assignableTypes = {DigitalHumanAdminController.class, DigitalHumanActiveController.class})
public class DigitalHumanExceptionHandler {

    @ExceptionHandler(DigitalHumanException.class)
    public ResponseEntity<Map<String, String>> handle(DigitalHumanException error) {
        return ResponseEntity.status(error.status()).body(Map.of("message", error.getMessage()));
    }
}
