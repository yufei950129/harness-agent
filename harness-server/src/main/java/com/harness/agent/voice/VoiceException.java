package com.harness.agent.voice;

import org.springframework.http.HttpStatus;

/** 语音识别服务可映射为 HTTP 状态码的异常。 */
public class VoiceException extends RuntimeException {

    private final HttpStatus status;

    public VoiceException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
