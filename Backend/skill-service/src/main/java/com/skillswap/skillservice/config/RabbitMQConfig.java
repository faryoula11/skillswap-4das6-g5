package com.skillswap.skillservice.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuration RabbitMQ pour skill-service (conforme au Dossier Technique section 6.2 & Tableau 16) :
 * - Producteur : publie userskill.created / userskill.deleted sur skillswap.events
 * - Consommateur : écoute review.created / review.deleted sur skill.review.queue (recalcul note moyenne)
 */
@Configuration
public class RabbitMQConfig {

    public static final String EVENTS_EXCHANGE = "skillswap.events";

    // File sortante / historique des événements UserSkill
    public static final String USERSKILL_QUEUE = "skillswap.userskill.queue";
    public static final String ROUTING_KEY_CREATED = "userskill.created";
    public static final String ROUTING_KEY_DELETED = "userskill.deleted";
    public static final String ROUTING_KEY_ALL = "userskill.*";

    // File entrante dédiée aux avis provenant de review-service (Malek)
    public static final String REVIEW_QUEUE = "skill.review.queue";
    public static final String ROUTING_KEY_REVIEW_ALL = "review.*";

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
    public Queue skillReviewQueue() {
        return new Queue(REVIEW_QUEUE, true);
    }

    @Bean
    public Binding skillReviewBinding(Queue skillReviewQueue, TopicExchange skillswapEventsExchange) {
        return BindingBuilder.bind(skillReviewQueue)
                .to(skillswapEventsExchange)
                .with(ROUTING_KEY_REVIEW_ALL);
    }

    /**
     * TypePrecedence.INFERRED permet de désérialiser les messages JSON provenant d'autres microservices
     * (ex: tn.esprit.reviewservice...ReviewEvent) sans erreur ClassNotFoundException sur __TypeId__.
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

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter jacksonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jacksonMessageConverter);
        return template;
    }
}
