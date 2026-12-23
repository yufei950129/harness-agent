package com.harness.agent.controller;

import com.harness.agent.gaussian.GaussianSceneException;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** 将 3D 场景异常转换为前端可读的中文提示。 */
@RestControllerAdvice(assignableTypes = {GaussianSceneController.class, GaussianSceneAdminController.class})
public class GaussianSceneExceptionHandler {
    @ExceptionHandler(GaussianSceneException.class)
    public ResponseEntity<Map<String, String>> handle(GaussianSceneException error) {
        return ResponseEntity.status(error.status()).body(Map.of("message", error.getMessage()));
    }
}
