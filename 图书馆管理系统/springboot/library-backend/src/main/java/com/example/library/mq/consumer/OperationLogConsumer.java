package com.example.library.mq.consumer;

import com.example.library.audit.entity.OperationLog;
import com.example.library.audit.mapper.OperationLogMapper;
import com.example.library.mq.config.RabbitMQConfig;
import com.example.library.mq.dto.OperationLogMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.springframework.dao.DuplicateKeyException;

@Slf4j
@Component
@RequiredArgsConstructor
public class OperationLogConsumer {

    private final ObjectMapper objectMapper;
    private final OperationLogMapper operationLogMapper;

    @RabbitListener(queues = RabbitMQConfig.OPERATION_LOG_QUEUE)
    public void receive(String message) throws Exception {
        OperationLogMessage dto =
                objectMapper.readValue(message, OperationLogMessage.class);

        if (dto.getMessageId() == null || dto.getMessageId().isBlank()) {
            throw new IllegalArgumentException("操作日志消息缺少 messageId");
        }

        OperationLog operationLogEntity = new OperationLog();
        BeanUtils.copyProperties(dto, operationLogEntity);

        try {
            operationLogMapper.insert(operationLogEntity);
        } catch (DuplicateKeyException e) {
            boolean alreadySaved = operationLogMapper.selectCount(
                    Wrappers.<OperationLog>lambdaQuery()
                            .eq(OperationLog::getMessageId, dto.getMessageId())
            ) > 0;
            if (!alreadySaved) {
                throw e;
            }
            log.info("忽略重复操作日志：messageId={}", dto.getMessageId());
            return;
        }
        log.info("操作日志已入库：messageId={}", dto.getMessageId());
    }
}