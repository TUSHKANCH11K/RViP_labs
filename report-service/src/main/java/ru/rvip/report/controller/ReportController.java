package ru.rvip.report.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.rvip.common.error.ErrorResponse;
import ru.rvip.report.dto.ReportExportResponse;
import ru.rvip.report.dto.ReportPageResponse;
import ru.rvip.report.dto.ReportStatus;
import ru.rvip.report.dto.ReportSummaryResponse;
import ru.rvip.report.service.ReportService;

import java.time.LocalDate;

@Validated
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
@Tag(name = "Отчеты", description = "Отчет по договорам. Данные запрашиваются у сервиса договоров")
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/contracts")
    @Operation(summary = "Список договоров для отчета",
            description = "Фильтры необязательны. Сортировка по дате открытия по убыванию. page по умолчанию 0, limit по умолчанию 20. У каждой строки есть durationDays.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Страница отчета"),
            @ApiResponse(responseCode = "400", description = "Некорректные параметры",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "Сервис договоров недоступен",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ReportPageResponse contracts(
            @Parameter(description = "Статус договора", example = "ACTIVE")
            @RequestParam(required = false) ReportStatus status,
            @Parameter(description = "Ответственный менеджер, без учета регистра", example = "Иванова Анна")
            @RequestParam(required = false) String managerName,
            @Parameter(description = "Дата открытия от, включительно", example = "2024-01-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate openedFrom,
            @Parameter(description = "Дата открытия до, включительно", example = "2026-12-31")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate openedTo,
            @Parameter(description = "Номер страницы, с нуля", example = "0")
            @RequestParam(defaultValue = "0") @jakarta.validation.constraints.Min(value = 0, message = "page не может быть отрицательным") int page,
            @Parameter(description = "Размер страницы", example = "20")
            @RequestParam(defaultValue = "20")
            @jakarta.validation.constraints.Min(value = 1, message = "limit должен быть не меньше 1")
            @jakarta.validation.constraints.Max(value = 100, message = "limit не больше 100") int limit) {
        return reportService.findContracts(status, managerName, openedFrom, openedTo, page, limit);
    }

    @GetMapping("/contracts/summary")
    @Operation(summary = "Сводка по договорам")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Сводка"),
            @ApiResponse(responseCode = "503", description = "Сервис договоров недоступен",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ReportSummaryResponse summary() {
        return reportService.summary();
    }

    @PostMapping("/contracts/export")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Асинхронный экспорт отчета в CSV через очередь",
            description = "Те же фильтры, что у списка, без пагинации. CSV публикуется в RabbitMQ; file-service сохраняет файл в MinIO чуть позже. Ответ 202 QUEUED.")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Сообщение поставлено в очередь"),
            @ApiResponse(responseCode = "400", description = "Некорректные параметры",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "Сервис договоров или RabbitMQ недоступен",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ReportExportResponse export(
            @Parameter(description = "Статус договора", example = "ACTIVE")
            @RequestParam(required = false) ReportStatus status,
            @Parameter(description = "Ответственный менеджер", example = "Иванова Анна")
            @RequestParam(required = false) String managerName,
            @Parameter(description = "Дата открытия от", example = "2024-01-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate openedFrom,
            @Parameter(description = "Дата открытия до", example = "2026-12-31")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate openedTo) {
        return reportService.exportContracts(status, managerName, openedFrom, openedTo);
    }
}
