package com.skillswap.credit.config;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfig {

    public static final String EVENTS_EXCHANGE = "skillswap.events";
    public static final String CREDIT_QUEUE = "credit-service.queue";
    public static final String CREDIT_DLX = "credit-service.dlx";
    public static final String CREDIT_DLQ = "credit-service.dlq";
    public static final String CREDIT_DLQ_ROUTING_KEY = "credit-service.dead";

    public static final String RK_USER_REGISTERED = "user.registered";
    public static final String RK_USER_DELETED = "user.deleted";
    public static final String RK_EXCHANGE_COMPLETED = "exchange.completed";
    public static final String RK_EXCHANGE_CANCELLED = "exchange.cancelled";

    public static final String RK_CREDIT_TRANSFERRED = "credit.transferred";
    public static final String RK_CREDIT_REFUNDED = "credit.refunded";
    public static final String RK_CREDIT_LOW_BALANCE = "credit.low-balance";

    @Bean
    public TopicExchange skillswapEventsExchange() {
        return ExchangeBuilder.topicExchange(EVENTS_EXCHANGE).durable(true).build();
    }

    @Bean
    public DirectExchange creditDeadLetterExchange() {
        return ExchangeBuilder.directExchange(CREDIT_DLX).durable(true).build();
    }

    @Bean
    public Queue creditServiceQueue() {
        return QueueBuilder.durable(CREDIT_QUEUE)
                .withArgument("x-dead-letter-exchange", CREDIT_DLX)
                .withArgument("x-dead-letter-routing-key", CREDIT_DLQ_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue creditServiceDlq() {
        return QueueBuilder.durable(CREDIT_DLQ).build();
    }

    @Bean
    public Binding dlqBinding(Queue creditServiceDlq, DirectExchange creditDeadLetterExchange) {
        return BindingBuilder.bind(creditServiceDlq).to(creditDeadLetterExchange).with(CREDIT_DLQ_ROUTING_KEY);
    }

    @Bean
    public Binding userRegisteredBinding(Queue creditServiceQueue, TopicExchange skillswapEventsExchange) {
        return BindingBuilder.bind(creditServiceQueue).to(skillswapEventsExchange).with(RK_USER_REGISTERED);
    }

    @Bean
    public Binding userDeletedBinding(Queue creditServiceQueue, TopicExchange skillswapEventsExchange) {
        return BindingBuilder.bind(creditServiceQueue).to(skillswapEventsExchange).with(RK_USER_DELETED);
    }

    @Bean
    public Binding exchangeCompletedBinding(Queue creditServiceQueue, TopicExchange skillswapEventsExchange) {
        return BindingBuilder.bind(creditServiceQueue).to(skillswapEventsExchange).with(RK_EXCHANGE_COMPLETED);
    }

    @Bean
    public Binding exchangeCancelledBinding(Queue creditServiceQueue, TopicExchange skillswapEventsExchange) {
        return BindingBuilder.bind(creditServiceQueue).to(skillswapEventsExchange).with(RK_EXCHANGE_CANCELLED);
    }

    @Bean
    public MessageConverter jacksonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter jacksonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jacksonMessageConverter);
        return template;
    }
}
