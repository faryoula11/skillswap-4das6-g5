package com.skillswap.recommendationservice.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration RabbitMQ de recommendation-service (MS7).
 * Se branche sur le même TopicExchange partagé "skillswap.events" que skill-service et learning-service.
 */
@Configuration
public class RabbitMQConfig {

    public static final String EVENTS_EXCHANGE = "skillswap.events";

    // Domaine Amal (skill-service) : actif dès maintenant
    public static final String USERSKILL_QUEUE = "recommendation.userskill.queue";
    public static final String USERSKILL_ROUTING_KEY = "userskill.*";

    // Clés de routage réservées aux coéquipiers (Tableau 31 - Dossier Technique)
    public static final String EXCHANGE_COMPLETED_KEY = "exchange.completed";
    public static final String REVIEW_CREATED_KEY = "review.created";

    @Bean
    public TopicExchange skillswapEventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    @Bean
    public Queue recommendationUserSkillQueue() {
        return new Queue(USERSKILL_QUEUE, true);
    }

    @Bean
    public Binding recommendationUserSkillBinding(Queue recommendationUserSkillQueue,
                                                  TopicExchange skillswapEventsExchange) {
        return BindingBuilder.bind(recommendationUserSkillQueue)
            .to(skillswapEventsExchange)
            .with(USERSKILL_ROUTING_KEY);
    }

    /**
     * Utilise TypePrecedence.INFERRED pour désérialiser proprement les messages JSON
     * venant de skill-service (en-tête __TypeId__ = com.skillswap.skillservice.dto.UserSkillEvent).
     */
    @Bean
    public MessageConverter jacksonMessageConverter(ObjectMapper objectMapper) {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter(objectMapper);
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        typeMapper.setTrustedPackages("*");
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }
}
