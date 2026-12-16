package com.example.library.common;

import lombok.Getter;

@Getter
public class BusinessException extends RuntimeException {//事务报错回滚

    private final Integer code;

    public BusinessException(Integer code, String message) {
        super(message);
        this.code = code;
    }
}
