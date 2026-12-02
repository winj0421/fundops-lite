package com.fundops.common;

// 请求过于频繁（限流触发），对应 HTTP 429
public class TooManyRequestsException extends RuntimeException {

    public TooManyRequestsException(String message) {
        super(message);
    }
}
