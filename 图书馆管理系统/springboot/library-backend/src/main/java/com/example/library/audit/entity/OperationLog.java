package com.example.library.audit.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("operation_log")
public class OperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;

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

    private LocalDateTime createTime;

    private String messageId;
}

