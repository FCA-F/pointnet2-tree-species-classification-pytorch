package com.example.library.mq.dto;

import lombok.Data;

@Data
public class OperationLogMessage {

    private String username;
    private String role;
    private String operation;
    private String requestMethod;
    private String requestUri;
    private Integer statusCode;
    private Integer success;
    private String errorMessage;
    private Long costTime;
    private String ip;
    private String messageId;
}