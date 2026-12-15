package com.skillswap.credit.messaging.listener;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import com.skillswap.credit.config.RabbitConfig;
import com.skillswap.credit.messaging.event.*;
import com.skillswap.credit.service.CreditService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
public class CreditEventListener {

    private static final Logger log = LoggerFactory.getLogger(CreditEventListener.class);
    private final CreditService creditService;
    private final ObjectMapper objectMapper;

    public CreditEventListener(CreditService creditService, ObjectMapper objectMapper) {
        this.creditService = creditService;
        this.objectMapper = objectMapper;
    }

    @RabbitListener(queues = RabbitConfig.CREDIT_QUEUE)
    public void onMessage(
            Message message,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag,
            @Header(AmqpHeaders.RECEIVED_ROUTING_KEY) String routingKey
    ) throws IOException {
        try {
            switch (routingKey) {
                case RabbitConfig.RK_USER_REGISTERED -> {
                    UserRegisteredEvent event = objectMapper.readValue(message.getBody(), UserRegisteredEvent.class);
                    creditService.handleUserRegistered(event);
                }
                case RabbitConfig.RK_USER_DELETED -> {
                    UserDeletedEvent event = objectMapper.readValue(message.getBody(), UserDeletedEvent.class);
                    creditService.handleUserDeleted(event);
                }
                case RabbitConfig.RK_EXCHANGE_COMPLETED -> {
                    ExchangeCompletedEvent event = objectMapper.readValue(message.getBody(), ExchangeCompletedEvent.class);
                    creditService.handleExchangeCompleted(event);
                }
                case RabbitConfig.RK_EXCHANGE_CANCELLED -> {
                    ExchangeCancelledEvent event = objectMapper.readValue(message.getBody(), ExchangeCancelledEvent.class);
                    creditService.handleExchangeCancelled(event);
                }
                default -> log.warn("Clé de routage ignorée par credit-service : {}", routingKey);
            }
            channel.basicAck(deliveryTag, false);
        } catch (Exception ex) {
            log.error("Erreur lors du traitement de l'événement [{}] : {}", routingKey, ex.getMessage(), ex);
            // Relance l'exception pour déclencher les 3 tentatives puis l'envoi en DLQ (default-requeue-rejected=false)
            throw new IllegalStateException("Échec traitement événement RabbitMQ : " + routingKey, ex);
        }
    }
}
