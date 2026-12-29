package tn.esprit.exchangeservice.Controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import tn.esprit.exchangeservice.config.WelcomeMessage;
import org.springframework.cloud.context.refresh.ContextRefresher;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/exchanges")
@Tag(name = "Configuration Exchange")
public class ExchangeConfigController {
    private final WelcomeMessage welcome;
    private final ContextRefresher refresher;

    public ExchangeConfigController(WelcomeMessage welcome, ContextRefresher refresher) {
        this.welcome = welcome;
        this.refresher = refresher;
    }

    @GetMapping("/welcome")
    @Operation(summary = "Lire le message de bienvenue configuré pour Exchange")
    @ApiResponse(responseCode = "401", description = "Jeton requis")
    @ApiResponse(responseCode = "200", description = "Message courant", useReturnTypeSchema = true)
    public String welcome() {
        return welcome.text();
    }

    @PostMapping("/admin/refresh")
    @Operation(summary = "Recharger la configuration Exchange (ADMIN)",
            description = "Utilise le mécanisme de /actuator/refresh depuis la Gateway. Renvoie le message courant.")
    @ApiResponse(responseCode = "200", description = "Message après rechargement", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Jeton requis")
    @ApiResponse(responseCode = "403", description = "Rôle ADMIN requis")
    public String refresh() {
        refresher.refresh();
        return welcome.text();
    }
}
