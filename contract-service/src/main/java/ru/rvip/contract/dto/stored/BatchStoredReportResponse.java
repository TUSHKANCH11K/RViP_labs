package ru.rvip.contract.dto.stored;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Пакетная загрузка CSV-отчетов")
public record BatchStoredReportResponse(
        @Schema(example = "parallel")
        String mode,
        long totalDurationMs,
        List<BatchStoredReportItem> items
) {
}
