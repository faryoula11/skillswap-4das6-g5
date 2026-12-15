package com.skillswap.credit.messaging.publisher;

import com.skillswap.credit.config.RabbitConfig;
import com.skillswap.credit.messaging.event.CreditLowBalanceEvent;
import com.skillswap.credit.messaging.event.CreditRefundedEvent;
import com.skillswap.credit.messaging.event.CreditTransferredEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class CreditEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(CreditEventPublisher.class);
    private final RabbitTemplate rabbitTemplate;

    public CreditEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCreditTransferred(CreditTransferredEvent event) {
        send(RabbitConfig.RK_CREDIT_TRANSFERRED, event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCreditRefunded(CreditRefundedEvent event) {
        send(RabbitConfig.RK_CREDIT_REFUNDED, event);
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onCreditLowBalance(CreditLowBalanceEvent event) {
        send(RabbitConfig.RK_CREDIT_LOW_BALANCE, event);
    }

    private void send(String routingKey, Object payload) {
        try {
            rabbitTemplate.convertAndSend(RabbitConfig.EVENTS_EXCHANGE, routingKey, payload);
            log.debug("Événement publié sur {} -> {} : {}", RabbitConfig.EVENTS_EXCHANGE, routingKey, payload);
        } catch (AmqpException ex) {
            // Ne pas faire échouer l'appel REST déjà commité si le broker RabbitMQ est temporairement indisponible en dev local
            log.warn("Impossible de publier l'événement RabbitMQ [{}] : {}", routingKey, ex.getMessage());
        }
    }
}
