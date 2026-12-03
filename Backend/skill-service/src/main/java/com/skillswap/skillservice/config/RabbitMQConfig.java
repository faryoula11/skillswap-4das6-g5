package com.skillswap.skillservice.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration RabbitMQ pour skill-service (conforme au Dossier Technique section 6.2
 * et au workshop Communication Asynchrone AWD).
 */
@Configuration
public class RabbitMQConfig {

    public static final String EVENTS_EXCHANGE = "skillswap.events";
    public static final String USERSKILL_QUEUE = "skillswap.userskill.queue";
    public static final String ROUTING_KEY_CREATED = "userskill.created";
    public static final String ROUTING_KEY_DELETED = "userskill.deleted";
    public static final String ROUTING_KEY_ALL = "userskill.*";

    @Bean
    public TopicExchange skillswapEventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    @Bean
    public Queue userSkillQueue() {
        return new Queue(USERSKILL_QUEUE, true);
    }

    @Bean
    public Binding userSkillBinding(Queue userSkillQueue, TopicExchange skillswapEventsExchange) {
        return BindingBuilder.bind(userSkillQueue)
                .to(skillswapEventsExchange)
                .with(ROUTING_KEY_ALL);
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
