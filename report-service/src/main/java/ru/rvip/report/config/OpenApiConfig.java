package ru.rvip.report.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI reportServiceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Сервис отчетов")
                        .description("Лабораторные работы №2–4. Отчеты по договорам через contract-service и экспорт CSV в file-service.")
                        .version("0.1.0"));
    }
}
