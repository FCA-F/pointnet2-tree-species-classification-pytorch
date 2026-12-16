package com.example.library.mq.config;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class RabbitPublisherCallbackConfig {

    private final RabbitTemplate rabbitTemplate;

    @PostConstruct//在 RabbitTemplate 这个 Bean 初始化完成后执行一次
    public void init() {
        rabbitTemplate.setConfirmCallback((data, ack, cause) -> {
            String messageId = data == null ? null : data.getId();

            if (ack) {
                log.info("RabbitMQ 已确认接收消息：messageId={}", messageId);
            } else {
                log.error("RabbitMQ 未确认接收消息：messageId={}, cause={}",
                        messageId, cause);
            }
        });

        rabbitTemplate.setReturnsCallback(returned -> {
            log.error(
                    "消息无法路由到队列：exchange={}, routingKey={}, code={}, reason={}",
                    returned.getExchange(),
                    returned.getRoutingKey(),
                    returned.getReplyCode(),
                    returned.getReplyText()
            );
        });
    }


}