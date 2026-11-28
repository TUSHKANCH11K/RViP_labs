package ru.rvip.contract.dto.stored;

import io.swagger.v3.oas.annotations.media.Schema;
import ru.rvip.contract.dto.ContractReportResponse;

@Schema(description = "Последний сохранённый отчет и текущая сводка из БД")
public record LatestStoredReportResponse(
        StoredReportResponse report,
        ContractReportResponse currentSummary
) {
}
