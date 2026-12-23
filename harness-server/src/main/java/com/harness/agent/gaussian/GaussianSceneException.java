package com.harness.agent.gaussian;

import org.springframework.http.HttpStatus;

/** 3D 高斯泼溅场景业务异常。 */
public class GaussianSceneException extends RuntimeException {
    private final HttpStatus status;

    public GaussianSceneException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public GaussianSceneException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus status() {
        return status;
    }
}
