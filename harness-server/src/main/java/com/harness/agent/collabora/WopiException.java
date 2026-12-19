package com.harness.agent.collabora;

import org.springframework.http.HttpStatus;

/** WOPI 协议可映射为 HTTP 状态码的异常。 */
public class WopiException extends RuntimeException {

    private final HttpStatus status;

    public WopiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
