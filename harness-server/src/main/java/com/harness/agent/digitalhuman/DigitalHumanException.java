package com.harness.agent.digitalhuman;

import org.springframework.http.HttpStatus;

/** 数字人服务异常，携带应返回给前端的 HTTP 状态码。 */
public class DigitalHumanException extends RuntimeException {

    private final HttpStatus status;

    public DigitalHumanException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public DigitalHumanException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
