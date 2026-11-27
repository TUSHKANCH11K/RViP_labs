package ru.rvip.file.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI fileServiceOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Сервис файлов")
                        .description("Лабораторная работа №4. Хранение CSV-отчетов в MinIO.")
                        .version("0.1.0"));
    }
}
