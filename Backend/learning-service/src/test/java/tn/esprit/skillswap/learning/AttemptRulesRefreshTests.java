package tn.esprit.skillswap.learning;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.cloud.context.scope.refresh.RefreshScope;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.annotation.DirtiesContext;
import tn.esprit.skillswap.learning.service.AttemptRules;

import static org.assertj.core.api.Assertions.assertThat;

/** La limite de tentatives change sans redemarrage, mais seulement apres un refresh. */
@SpringBootTest(properties = {"eureka.client.enabled=false", "spring.datasource.url=jdbc:h2:mem:refreshdb"})
@DirtiesContext
class AttemptRulesRefreshTests {

    @Autowired
    private AttemptRules rules;

    @Autowired
    private RefreshScope refreshScope;

    @Autowired
    private ConfigurableApplicationContext context;

    @Test
    void maxAttemptsIsReloadedOnRefresh() {
        assertThat(rules.maxPerQuiz()).isEqualTo(3);

        TestPropertyValues.of("learning.attempts.max-per-quiz=5").applyTo(context);
        assertThat(rules.maxPerQuiz()).isEqualTo(3);

        refreshScope.refreshAll();
        assertThat(rules.maxPerQuiz()).isEqualTo(5);
    }
}
