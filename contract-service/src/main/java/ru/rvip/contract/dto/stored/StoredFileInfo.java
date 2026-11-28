package ru.rvip.contract.dto.stored;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;

@Schema(description = "Метаданные CSV-отчета в файловом хранилище")
public record StoredFileInfo(
        @Schema(example = "report-contracts-20261128-120000.csv")
        String fileName,
        @Schema(example = "1024")
        long size,
        OffsetDateTime lastModified
) {
}
