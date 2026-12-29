package com.skillswap.forumservice.messaging;

import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.DefaultJackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JavaTypeMapper;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Topologie RabbitMQ du forum :
 * - exchange topic commun "skillswap.events" (déclaré par chaque service, durable) ;
 * - file durable "forum-service.queue", liée à "userskill.*" (messages de skill-service) ;
 * - file morte "forum-service.dlq" : les messages en échec après 3 tentatives y arrivent.
 */
@Configuration
public class RabbitConfig {

    @Value("${app.rabbit.exchange}")
    private String exchangeName;

    @Value("${app.rabbit.queue}")
    private String queueName;

    @Value("${app.rabbit.dead-letter-exchange}")
    private String dlxName;

    @Value("${app.rabbit.dead-letter-queue}")
    private String dlqName;

    @Bean
    TopicExchange skillswapExchange() {
        return ExchangeBuilder.topicExchange(exchangeName).durable(true).build();
    }

    @Bean
    DirectExchange deadLetterExchange() {
        return ExchangeBuilder.directExchange(dlxName).durable(true).build();
    }

    @Bean
    Queue forumQueue() {
        return QueueBuilder.durable(queueName)
                .deadLetterExchange(dlxName)
                .deadLetterRoutingKey(dlqName)
                .build();
    }

    @Bean
    Queue forumDeadLetterQueue() {
        return QueueBuilder.durable(dlqName).build();
    }

    @Bean
    Binding userSkillBinding() {
        return BindingBuilder.bind(forumQueue()).to(skillswapExchange()).with(RoutingKeys.USERSKILL_ALL);
    }

    @Bean
    Binding deadLetterBinding() {
        return BindingBuilder.bind(forumDeadLetterQueue()).to(deadLetterExchange()).with(dlqName);
    }

    /**
     * Messages en JSON. INFERRED : on lit le message selon le type attendu par la méthode
     * (une Map), même si l'émetteur a mis le nom de sa propre classe Java dans les en-têtes.
     */
    @Bean
    MessageConverter jsonMessageConverter() {
        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();
        DefaultJackson2JavaTypeMapper typeMapper = new DefaultJackson2JavaTypeMapper();
        typeMapper.setTypePrecedence(Jackson2JavaTypeMapper.TypePrecedence.INFERRED);
        typeMapper.setTrustedPackages("*");
        converter.setJavaTypeMapper(typeMapper);
        return converter;
    }

    @Bean
    RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter jsonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter);
        return template;
    }
}
