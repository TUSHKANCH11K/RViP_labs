package ru.rvip.contract.dto.stored;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.OffsetDateTime;
import java.util.List;

@Schema(description = "Разобранный CSV-отчет из хранилища")
public record StoredReportResponse(
        @Schema(example = "report-contracts-20261128-120000.csv")
        String fileName,
        long size,
        int rowsCount,
        List<String> header,
        @Schema(description = "Первые до 50 строк данных")
        List<List<String>> rows,
        OffsetDateTime fetchedAt,
        long durationMs
) {
}
