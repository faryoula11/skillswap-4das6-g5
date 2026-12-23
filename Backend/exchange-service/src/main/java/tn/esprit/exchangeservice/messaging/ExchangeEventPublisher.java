package tn.esprit.exchangeservice.messaging;

import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;

import java.util.Map;

@Component
public class ExchangeEventPublisher {

    private static final String EXCHANGE = "skillswap.events";

    private final RabbitTemplate rabbitTemplate;
    private final JsonMapper jsonMapper;

    public ExchangeEventPublisher(
            RabbitTemplate rabbitTemplate,
            JsonMapper jsonMapper) {

        this.rabbitTemplate = rabbitTemplate;
        this.jsonMapper = jsonMapper;
    }

    public void publishCompleted(Long exchangeId) {

        Map<String, Object> event = Map.of(
                "eventId", "exchange-completed-" + exchangeId,
                "exchangeId", exchangeId
        );

        sendCompletedEvent(event);
    }

    public void publishCompleted(ExchangeCompletedEvent event) {

        sendCompletedEvent(event);
    }

    private void sendCompletedEvent(Object event) {

        Message message = MessageBuilder
                .withBody(jsonMapper.writeValueAsBytes(event))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setContentEncoding("UTF-8")
                .build();

        rabbitTemplate.send(
                EXCHANGE,
                "exchange.completed",
                message
        );

        System.out.println(
                "RABBITMQ : exchange.completed envoyé : " + event
        );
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