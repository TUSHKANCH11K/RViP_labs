package ru.rvip.report.health;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import ru.rvip.report.config.FileServiceProperties;

@Component
public class FileServiceHealthIndicator implements HealthIndicator {

    private final RestTemplate restTemplate;
    private final String healthUrl;

    public FileServiceHealthIndicator(RestTemplate fileRestTemplate, FileServiceProperties properties) {
        this.restTemplate = fileRestTemplate;
        String url = properties.url();
        if (url.endsWith("/")) {
            url = url.substring(0, url.length() - 1);
        }
        this.healthUrl = url + "/actuator/health";
    }

    @Override
    public Health health() {
        try {
            String body = restTemplate.getForObject(healthUrl, String.class);
            if (body != null && body.contains("\"UP\"")) {
                return Health.up().withDetail("fileService", "UP").build();
            }
            return Health.down().withDetail("fileService", "DOWN").build();
        } catch (RuntimeException exception) {
            return Health.down(exception).withDetail("fileService", "DOWN").build();
        }
    }
}
