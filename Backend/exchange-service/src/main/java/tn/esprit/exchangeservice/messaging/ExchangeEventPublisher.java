package tn.esprit.exchangeservice.messaging;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;

@Component
public class ExchangeEventPublisher {

    private static final String EXCHANGE = "skillswap.events";

    private final RabbitTemplate rabbitTemplate;

    public ExchangeEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishCompleted(Long exchangeId) {
        String json = """
        {
          "eventId": "exchange-completed-%d",
          "exchangeId": %d
        }
        """.formatted(exchangeId, exchangeId);

        System.out.println("RABBITMQ : publication de exchange.completed"
                + " pour exchangeId=" + exchangeId);

        rabbitTemplate.convertAndSend(
                EXCHANGE,
                "exchange.completed",
                json
        );

        System.out.println("RABBITMQ : convertAndSend terminé");
    }

    public void publishCancelled(Long exchangeId) {
        String json = """
        {
          "eventId": "exchange-cancelled-%d",
          "exchangeId": %d
        }
        """.formatted(exchangeId, exchangeId);

        System.out.println("RABBITMQ : tentative de publication pour exchangeId=" + exchangeId);

        rabbitTemplate.convertAndSend(
                EXCHANGE,
                "exchange.cancelled",
                json
        );

        System.out.println("RABBITMQ : convertAndSend terminé pour exchangeId=" + exchangeId);
    }

    public void publishTest() {
        String json = """
        {
          "eventId": "test-exchange-to-credit-002",
          "exchangeId": -1
        }
        """;

        rabbitTemplate.convertAndSend(
                EXCHANGE,
                "exchange.completed",
                json
        );

        System.out.println("TEST RabbitMQ : JSON envoye !");
    }
}