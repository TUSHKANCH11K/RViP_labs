package ru.rvip.contract.health;

import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.actuate.health.Status;
import org.springframework.stereotype.Component;
import ru.rvip.contract.client.FileStorageClient;

/**
 * Информационный индикатор доступности file-service.
 * При недоступности возвращает UNKNOWN, чтобы не ронять liveness/readiness и docker healthcheck.
 */
@Component("fileService")
public class FileServiceHealthIndicator implements HealthIndicator {

    private final FileStorageClient fileStorageClient;

    public FileServiceHealthIndicator(FileStorageClient fileStorageClient) {
        this.fileStorageClient = fileStorageClient;
    }

    @Override
    public Health health() {
        try {
            int count = fileStorageClient.listFiles().size();
            return Health.up()
                    .withDetail("files", count)
                    .build();
        } catch (Exception exception) {
            return Health.status(Status.UNKNOWN)
                    .withDetail("file-service", "unavailable")
                    .withDetail("reason", exception.getMessage())
                    .build();
        }
    }
}
