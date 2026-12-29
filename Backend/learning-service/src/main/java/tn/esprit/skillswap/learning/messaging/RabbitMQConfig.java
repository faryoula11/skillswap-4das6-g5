package tn.esprit.skillswap.learning.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ (actif si learning.rabbitmq.enabled=true).
 * Meme exchange que skill-service : TopicExchange "skillswap.events", messages en JSON.
 */
@Configuration
@ConditionalOnProperty(name = "learning.rabbitmq.enabled", havingValue = "true")
public class RabbitMQConfig {

    public static final String EVENTS_EXCHANGE = "skillswap.events";
    public static final String USERSKILL_DELETED = "userskill.deleted";
    public static final String USERSKILL_DELETED_QUEUE = "learning.userskill.deleted.queue";

    @Bean
    public TopicExchange skillswapEventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    /** File propre a learning-service : elle recoit les suppressions de competences publiees par skill-service. */
    @Bean
    public Queue userSkillDeletedQueue() {
        return new Queue(USERSKILL_DELETED_QUEUE, true);
    }

    @Bean
    public Binding userSkillDeletedBinding(Queue userSkillDeletedQueue, TopicExchange skillswapEventsExchange) {
        return BindingBuilder.bind(userSkillDeletedQueue).to(skillswapEventsExchange).with(USERSKILL_DELETED);
    }

    /**
     * JSON avec l'ObjectMapper de Spring Boot (dates ISO, champs inconnus ignores).
     * INFERRED : on lit le message dans le type du parametre du listener, pas dans la classe Java
     * de l'emetteur (en-tete __TypeId__ = com.skillswap.skillservice...UserSkillEvent).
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
