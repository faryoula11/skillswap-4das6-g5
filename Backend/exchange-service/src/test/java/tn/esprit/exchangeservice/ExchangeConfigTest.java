package tn.esprit.exchangeservice;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.cloud.autoconfigure.RefreshAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import tn.esprit.exchangeservice.Controllers.ExchangeConfigController;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExchangeConfigTest {
    @Configuration(proxyBeanMethods = false)
    @Import({RefreshAutoConfiguration.class, ExchangeConfigController.class,
            tn.esprit.exchangeservice.config.WelcomeMessage.class})
    static class Client {}

    @Test
    void reloadsTheMessageFromConfigServerWithoutRestarting() throws Exception {
        var value = new AtomicReference<>("central-v1");
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/exchange-service/", request -> {
            byte[] json = """
                    {"name":"exchange-service","profiles":["default"],"propertySources":[
                      {"name":"exchange-service.yml","source":{"welcome.message":"%s"}}]}
                    """.formatted(value.get()).getBytes(StandardCharsets.UTF_8);
            request.getResponseHeaders().set("Content-Type", "application/json");
            request.sendResponseHeaders(200, json.length);
            try (var out = request.getResponseBody()) { out.write(json); }
        });
        server.start();
        String url = "--CONFIG_SERVER_URL=http://127.0.0.1:" + server.getAddress().getPort();
        try (var context = new SpringApplicationBuilder(Client.class)
                .web(WebApplicationType.NONE).run(url)) {
            var controller = context.getBean(ExchangeConfigController.class);
            assertEquals("central-v1", controller.welcome());
            value.set("central-v2");
            assertEquals("central-v1", controller.welcome());
            assertEquals("central-v2", controller.refresh());
            assertEquals("central-v2", controller.welcome());
        } finally {
            server.stop(0);
        }
        try (var context = new SpringApplicationBuilder(Client.class)
                .web(WebApplicationType.NONE).run(url)) {
            assertEquals("Bienvenue sur SkillSwap Exchange (configuration locale)",
                    context.getBean(ExchangeConfigController.class).welcome());
        }
    }
}
