package com.skillswap.skillservice.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint de démonstration Spring Cloud Config Server + rafraîchissement dynamique (@RefreshScope + /actuator/refresh).
 */
@RestController
@RequestMapping("/api/skills")
@RefreshScope
@Tag(name = "Configuration Centralisée", description = "Vérification de la configuration chargée depuis Spring Cloud Config Server")
public class ConfigDemoController {

    @Value("${welcome.message:Welcome to SkillSwap Skill Service}")
    private String welcomeMessage;

    @GetMapping("/welcome")
    @Operation(
        summary = "Afficher le message chargé depuis Spring Cloud Config Server",
        description = "Retourne la propriété welcome.message (rafraîchissable à chaud via POST /actuator/refresh grâce à @RefreshScope)."
    )
    public String welcome() {
        return welcomeMessage;
    }
}
