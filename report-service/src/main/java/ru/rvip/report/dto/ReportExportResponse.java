package ru.rvip.report.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Результат экспорта отчета в файловое хранилище")
public record ReportExportResponse(
        @Schema(example = "report-contracts-20261128-120000.csv")
        String fileName,
        @Schema(example = "2048")
        long size,
        @Schema(example = "12")
        long rowsCount,
        @Schema(example = "/api/files/report-contracts-20261128-120000.csv")
        String downloadUrl
) {
}
