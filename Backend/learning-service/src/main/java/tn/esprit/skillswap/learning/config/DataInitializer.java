package tn.esprit.skillswap.learning.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tn.esprit.skillswap.learning.model.Badge;
import tn.esprit.skillswap.learning.repository.BadgeRepository;

/** Badges par defaut : on attribue le plus eleve dont le seuil est atteint. */
@Configuration
public class DataInitializer {

    @Bean
    CommandLineRunner seedBadges(BadgeRepository badges) {
        return args -> {
            if (badges.count() == 0) {
                badges.save(new Badge("BRONZE", "Badge Bronze", "Competence validee (score d'au moins 70 %)", 70));
                badges.save(new Badge("SILVER", "Badge Argent", "Tres bonne maitrise (score d'au moins 85 %)", 85));
                badges.save(new Badge("GOLD", "Badge Or", "Excellence (score d'au moins 95 %)", 95));
            }
        };
    }
}
