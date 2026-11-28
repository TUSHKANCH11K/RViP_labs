package ru.rvip.contract.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "file-service")
public record FileServiceProperties(String url) {
}
