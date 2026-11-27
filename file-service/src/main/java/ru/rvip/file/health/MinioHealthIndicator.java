package ru.rvip.file.health;

import io.minio.BucketExistsArgs;
import io.minio.MinioClient;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;
import ru.rvip.file.config.MinioProperties;

@Component
public class MinioHealthIndicator implements HealthIndicator {

    private final MinioClient minioClient;
    private final MinioProperties properties;

    public MinioHealthIndicator(MinioClient minioClient, MinioProperties properties) {
        this.minioClient = minioClient;
        this.properties = properties;
    }

    @Override
    public Health health() {
        try {
            boolean exists = minioClient.bucketExists(BucketExistsArgs.builder()
                    .bucket(properties.bucket())
                    .build());
            if (exists) {
                return Health.up().withDetail("bucket", properties.bucket()).build();
            }
            return Health.down().withDetail("bucket", properties.bucket()).withDetail("reason", "missing").build();
        } catch (Exception exception) {
            return Health.down(exception).withDetail("bucket", properties.bucket()).build();
        }
    }
}
