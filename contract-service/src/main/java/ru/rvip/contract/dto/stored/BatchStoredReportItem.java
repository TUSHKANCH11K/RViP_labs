package ru.rvip.contract.dto.stored;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Результат загрузки одного файла в batch")
public record BatchStoredReportItem(
        String fileName,
        BatchItemStatus status,
        StoredReportResponse report,
        String message
) {
}
