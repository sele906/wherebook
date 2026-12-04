package com.sele906.chaekeodi.common.exception;

// 요청이 몰려 외부 API 대기열이 밀려 있음 (잠시 후 다시 보내면 성공) → 503
public class ServiceBusyException extends RuntimeException {

    // 원인 예외가 없는 경우
    public ServiceBusyException(String message) {
        super(message);
    }

    // 원인 예외가 있는 경우
    public ServiceBusyException(String message, Throwable cause) {
        super(message, cause);
    }
}
