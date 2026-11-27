package ru.rvip.report.client;

import java.time.OffsetDateTime;

public record FileUploadResult(
        String fileName,
        long size,
        String contentType,
        OffsetDateTime uploadedAt
) {
}
