package ru.rvip.gateway.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration
public class GatewayConfig {

    private static final Logger log = LoggerFactory.getLogger(GatewayConfig.class);

    @Bean
    public OpenAPI gatewayOpenApi() {
        SecurityScheme bearerAuth = new SecurityScheme()
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .bearerFormat("JWT")
                .description("JWT, полученный через POST /api/auth/login (HS256, заголовок Authorization: Bearer <token>)");
        return new OpenAPI()
                .components(new Components().addSecuritySchemes("bearerAuth", bearerAuth))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
                .info(new Info()
                .title("Шлюз учета договоров")
                .description("Единая точка входа: /api/contracts/**, /api/stored-reports/**, /api/reports/**, /api/files/** (GET/DELETE). "
                        + "GET /api/contracts/sorted — параллельная сортировка слиянием, параметр threads. "
                        + "GET /api/contracts/sorted/demo — пример алгоритма. "
                        + "GET /api/contracts/sorted/benchmark — замер на разном числе потоков. "
                        + "POST и DELETE /api/contracts/seed — только роль ADMIN. "
                        + "POST /api/reports/contracts/export — асинхронный (202 QUEUED) через RabbitMQ. "
                        + "GET /api/stored-reports/** — CSV из MinIO через CompletableFuture в contract-service. "
                        + "POST /api/files через шлюз закрыт. GET /api/contracts/search через шлюз закрыт. "
                        + "Аутентификация: JWT (bearerAuth).")
                .version("0.1.0"));
    }

    @Bean
    public ApplicationRunner logRoutes(RouteLocator routeLocator) {
        return args -> routeLocator.getRoutes()
                .subscribe(route -> log.info("Маршрут {} -> {}", route.getId(), route.getUri()));
    }
}
