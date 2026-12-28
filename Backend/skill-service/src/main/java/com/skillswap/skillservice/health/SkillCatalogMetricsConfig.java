package com.skillswap.skillservice.health;

import com.skillswap.skillservice.model.SkillType;
import com.skillswap.skillservice.repository.CategoryRepository;
import com.skillswap.skillservice.repository.SkillRepository;
import com.skillswap.skillservice.repository.UserSkillRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Configuration;

/**
 * Métriques métier personnalisées exposées sur /actuator/prometheus pour Grafana.
 */
@Configuration
public class SkillCatalogMetricsConfig {

    public SkillCatalogMetricsConfig(MeterRegistry meterRegistry,
                                     CategoryRepository categoryRepository,
                                     SkillRepository skillRepository,
                                     UserSkillRepository userSkillRepository) {
        Gauge.builder("skillswap.catalog.categories.total", categoryRepository, CategoryRepository::count)
            .description("Nombre total de catégories dans le catalogue SkillSwap")
            .register(meterRegistry);

        Gauge.builder("skillswap.catalog.skills.total", skillRepository, SkillRepository::count)
            .description("Nombre total de compétences dans le catalogue SkillSwap")
            .register(meterRegistry);

        Gauge.builder("skillswap.userskills.offered.total", userSkillRepository,
                repo -> repo.countByTypeAndActiveTrue(SkillType.OFFERED))
            .description("Nombre total d'offres actives (OFFERED) par les mentors")
            .register(meterRegistry);

        Gauge.builder("skillswap.userskills.wanted.total", userSkillRepository,
                repo -> repo.countByTypeAndActiveTrue(SkillType.WANTED))
            .description("Nombre total de demandes actives (WANTED) par les apprenants")
            .register(meterRegistry);
    }
}
