package ru.rvip.file.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "Результат загрузки файла")
public record FileUploadResponse(
        @Schema(example = "report-contracts-20261128-120000.csv")
        String fileName,
        @Schema(example = "1024")
        long size,
        @Schema(example = "text/csv")
        String contentType,
        OffsetDateTime uploadedAt
) {
}
