package com.example.library.mq.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;


@Configuration
public class RabbitMQConfig {
    /*
    RabbitMQ 最核心的 4 个概念
    1. Queue（队列）：存消息的地方，消费者从这里拿消息
    2. Exchange（交换机）：生产者把消息发给交换机，由交换机决定把消息发到哪个队列
    3. Routing Key（路由键）：消息的 “地址标签”，交换机根据这个标签匹配队列
    4. Binding（绑定）：把「队列 + 交换机 + 路由键」三者绑定起来，建立对应关系
     */

    public static final String OPERATION_LOG_QUEUE =
            "library.operation-log.queue";

    public static final String OPERATION_LOG_EXCHANGE =
            "library.operation-log.exchange";

    public static final String OPERATION_LOG_ROUTING_KEY =
            "library.operation-log";

    @Bean
    public Queue operationLogQueue() {
       // return new Queue(OPERATION_LOG_QUEUE, true);//`true` = durable（持久化）;开启后：RabbitMQ 重启、宕机，这个队列不会消失，重启后还在
        return QueueBuilder
                .durable(OPERATION_LOG_QUEUE)//主队列，持久化
                .deadLetterExchange(OPERATION_LOG_DEAD_EXCHANGE)//死信去哪个"交换机"
                .deadLetterRoutingKey(OPERATION_LOG_DEAD_ROUTING_KEY)//死信用什么路由键
                .build();
    }

    @Bean
    public DirectExchange operationLogExchange() {
        return new DirectExchange(OPERATION_LOG_EXCHANGE, true, false);
    }

    @Bean
    public Binding operationLogBinding(
            Queue operationLogQueue,
            DirectExchange operationLogExchange
    ) {
        return BindingBuilder//把「队列」绑定到「交换机」上，并且指定用哪个路由键匹配
                .bind(operationLogQueue)//队列
                .to(operationLogExchange)//交换机
                .with(OPERATION_LOG_ROUTING_KEY);//指定什么类型的消息让交换机给这个队列
    }

    //死信配置
    public static final String OPERATION_LOG_DEAD_EXCHANGE =
            "library.operation-log.dead.exchange";

    public static final String OPERATION_LOG_DEAD_QUEUE =
            "library.operation-log.dead.queue";

    public static final String OPERATION_LOG_DEAD_ROUTING_KEY =
            "library.operation-log.dead";

    @Bean
    public Queue operationLogDeadQueue() {
        return new Queue(OPERATION_LOG_DEAD_QUEUE, true);
    }

    @Bean
    public DirectExchange operationLogDeadExchange() {
        return new DirectExchange(OPERATION_LOG_DEAD_EXCHANGE, true, false);
    }

    @Bean
    public Binding operationLogDeadBinding() {
        return BindingBuilder
                .bind(operationLogDeadQueue())
                .to(operationLogDeadExchange())
                .with(OPERATION_LOG_DEAD_ROUTING_KEY);
    }
}