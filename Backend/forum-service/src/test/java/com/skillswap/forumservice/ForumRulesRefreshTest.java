package com.skillswap.forumservice;

import com.skillswap.forumservice.config.ForumRules;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.cloud.context.scope.refresh.RefreshScope;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.annotation.DirtiesContext;

import static org.assertj.core.api.Assertions.assertThat;

/** La règle du forum change sans redémarrage, mais seulement après un refresh (comme POST /actuator/refresh). */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:forumrefresh;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.cloud.config.enabled=false",
        "spring.cloud.discovery.enabled=false",
        "eureka.client.enabled=false",
        "spring.rabbitmq.listener.simple.auto-startup=false"
})
@DirtiesContext
class ForumRulesRefreshTest {

    @Autowired
    private ForumRules rules;

    @Autowired
    private RefreshScope refreshScope;

    @Autowired
    private ConfigurableApplicationContext context;

    @MockBean
    private RabbitTemplate rabbitTemplate;

    @Test
    void minAnswerLengthIsReloadedOnRefresh() {
        assertThat(rules.minAnswerLength()).isEqualTo(10);

        // On change la valeur (comme si on modifiait forum-service.yml dans le Config Server)...
        TestPropertyValues.of("forum.rules.min-answer-length=30").applyTo(context);
        // ... rien ne change tant qu'on n'a pas demandé de refresh,
        assertThat(rules.minAnswerLength()).isEqualTo(10);

        // ... puis le refresh recrée le bean avec la nouvelle valeur, sans redémarrage.
        refreshScope.refreshAll();
        assertThat(rules.minAnswerLength()).isEqualTo(30);
    }
}
