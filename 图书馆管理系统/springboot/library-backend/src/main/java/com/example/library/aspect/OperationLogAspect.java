package com.example.library.aspect;

import com.example.library.annotation.LogOperation;
import com.example.library.audit.entity.OperationLog;
import com.example.library.common.Result;
import com.example.library.common.util.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.example.library.mq.config.RabbitMQConfig;
import com.example.library.mq.dto.OperationLogMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.BeanUtils;
import java.util.UUID;
import org.springframework.amqp.rabbit.connection.CorrelationData;

@Slf4j//代写构造日志，private static final org.slf4j.Logger log =org.slf4j.LoggerFactory.getLogger(OperationLogAspect.class);
@Aspect
@Component
@RequiredArgsConstructor//自动生成构造函数
public class OperationLogAspect {

    private final JwtUtil jwtUtil;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;

    @Around("@annotation(logOperation)")//环绕捕捉operationLog标签
    public Object recordLog(
            ProceedingJoinPoint joinPoint, //事件
            LogOperation logOperation//注解实例
    ) throws Throwable {
        long startTime = System.currentTimeMillis();

        OperationLog operationLogEntity = new OperationLog();
        operationLogEntity.setOperation(logOperation.value());

        HttpServletRequest request = getRequest();
        if (request != null) {
            operationLogEntity.setRequestMethod(request.getMethod());
            operationLogEntity.setRequestUri(request.getRequestURI());
            operationLogEntity.setIp(getClientIp(request));

            String token = request.getHeader("Authorization");
            if (token != null && token.startsWith("Bearer ")) {
                token = token.substring(7);

                try {
                    operationLogEntity.setUsername(jwtUtil.getUsername(token));
                    operationLogEntity.setRole(jwtUtil.getRole(token));
                } catch (Exception e) {
                    log.warn("解析 token 失败，操作日志不记录用户信息");
                }
            }
        }

        try {
            Object result = joinPoint.proceed();//事件运行

            operationLogEntity.setSuccess(1);

            if (result instanceof Result<?> r) {
                operationLogEntity.setStatusCode(r.getCode());
                if (r.getCode() != 200) {
                    operationLogEntity.setSuccess(0);
                    operationLogEntity.setErrorMessage(r.getMessage());
                }
            }

            return result;
        } catch (Exception e) {
            operationLogEntity.setSuccess(0);
            operationLogEntity.setStatusCode(500);
            operationLogEntity.setErrorMessage(e.getMessage());
            throw e;
        } finally {
            long costTime = System.currentTimeMillis() - startTime;
            operationLogEntity.setCostTime(costTime);

            try {
                OperationLogMessage message = new OperationLogMessage();
                BeanUtils.copyProperties(operationLogEntity, message);
                message.setMessageId(UUID.randomUUID().toString());

                String json = objectMapper.writeValueAsString(message);

                rabbitTemplate.convertAndSend(//传给MQ
                        RabbitMQConfig.OPERATION_LOG_EXCHANGE,
                        RabbitMQConfig.OPERATION_LOG_ROUTING_KEY,
                        json,
                        new CorrelationData(message.getMessageId())//消息ID，防止重复插入
                );
            } catch (Exception e) {
                log.error("发送操作日志 MQ 消息失败", e);
            }
        }
    }

    private HttpServletRequest getRequest() {
        ServletRequestAttributes attributes =(ServletRequestAttributes) RequestContextHolder.getRequestAttributes();//请求上下文后转化子类型

        if (attributes == null) {
            return null;
        }

        return attributes.getRequest();
    }

    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");

        if (ip != null && !ip.isBlank()) {
            return ip.split(",")[0];
        }

        return request.getRemoteAddr();
    }
}
