package ru.rvip.report.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Результат постановки экспорта в очередь")
public record ReportExportResponse(
        @Schema(example = "3fa85f64-5717-4562-b3fc-2c963f66afa6")
        String messageId,
        @Schema(example = "report-contracts-20261128-120000.csv")
        String fileName,
        @Schema(example = "12")
        long rowsCount,
        @Schema(example = "QUEUED")
        String status,
        @Schema(example = "/api/files/report-contracts-20261128-120000.csv")
        String downloadUrl
) {
}
