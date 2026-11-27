package ru.rvip.file.config;

import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class BucketInitializer implements ApplicationRunner {

    private final MinioClient minioClient;
    private final MinioProperties properties;

    @Override
    public void run(ApplicationArguments args) {
        String bucket = properties.bucket();
        int attempt = 0;
        while (true) {
            attempt++;
            try {
                boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
                if (!exists) {
                    minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
                    log.info("Создан бакет MinIO: {}", bucket);
                } else {
                    log.info("Бакет MinIO уже существует: {}", bucket);
                }
                return;
            } catch (Exception exception) {
                log.warn("MinIO недоступен (попытка {}): {}", attempt, exception.getMessage());
                try {
                    Thread.sleep(Math.min(5_000L, 500L * attempt));
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Ожидание MinIO прервано", interrupted);
                }
            }
        }
    }
}
