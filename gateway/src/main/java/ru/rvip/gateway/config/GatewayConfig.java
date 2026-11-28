package ru.rvip.gateway.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

@Configuration
public class GatewayConfig {

    private static final Logger log = LoggerFactory.getLogger(GatewayConfig.class);

    @Bean
    public OpenAPI gatewayOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Шлюз учета договоров")
                .description("Единая точка входа: /api/contracts/**, /api/stored-reports/**, /api/reports/**, /api/files/** (GET/DELETE). "
                        + "POST /api/reports/contracts/export — асинхронный (202 QUEUED) через RabbitMQ. "
                        + "GET /api/stored-reports/** — CSV из MinIO через CompletableFuture в contract-service. "
                        + "POST /api/files через шлюз закрыт. GET /api/contracts/search через шлюз закрыт.")
                .version("0.1.0"));
    }

    @Bean
    public ApplicationRunner logRoutes(RouteLocator routeLocator) {
        return args -> routeLocator.getRoutes()
                .subscribe(route -> log.info("Маршрут {} -> {}", route.getId(), route.getUri()));
    }
}
