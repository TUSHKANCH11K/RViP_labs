package ru.rvip.contract.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.rvip.common.error.ErrorResponse;
import ru.rvip.contract.dto.stored.BatchStoredReportResponse;
import ru.rvip.contract.dto.stored.LatestStoredReportResponse;
import ru.rvip.contract.dto.stored.StoredFileInfo;
import ru.rvip.contract.dto.stored.StoredReportResponse;
import ru.rvip.contract.exception.InvalidBatchRequestException;
import ru.rvip.contract.service.StoredReportService;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;

@Slf4j
@RestController
@RequestMapping("/api/stored-reports")
@RequiredArgsConstructor
@Tag(name = "Сохранённые отчеты", description = "Асинхронное чтение CSV из file-service через CompletableFuture")
public class StoredReportController {

    private final StoredReportService storedReportService;

    @GetMapping
    @Operation(summary = "Список CSV-отчетов в файловом хранилище")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Список получен"),
            @ApiResponse(responseCode = "503", description = "Хранилище недоступно",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "504", description = "Таймаут ожидания",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public CompletableFuture<ResponseEntity<List<StoredFileInfo>>> list() {
        log.info("HTTP list thread={}", Thread.currentThread().getName());
        return storedReportService.listAsync().thenApply(ResponseEntity::ok);
    }

    @GetMapping("/latest")
    @Operation(summary = "Последний отчет из хранилища + сводка из БД",
            description = "thenCompose выбирает свежий файл, thenCombine параллельно подтягивает /api/contracts/report")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Отчет и сводка"),
            @ApiResponse(responseCode = "404", description = "В хранилище нет файлов",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "Хранилище недоступно",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "504", description = "Таймаут ожидания",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public CompletableFuture<ResponseEntity<LatestStoredReportResponse>> latest() {
        log.info("HTTP latest thread={}", Thread.currentThread().getName());
        return storedReportService.latestAsync().thenApply(ResponseEntity::ok);
    }

    @GetMapping("/batch")
    @Operation(summary = "Пакетная загрузка нескольких CSV",
            description = "parallel=true — allOf; parallel=false — последовательно. Сбой одного файла не роняет ответ.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Результаты по каждому файлу"),
            @ApiResponse(responseCode = "400", description = "Пустой names или больше 10 имён",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "Хранилище недоступно",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "504", description = "Таймаут ожидания",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public CompletableFuture<ResponseEntity<BatchStoredReportResponse>> batch(
            @Parameter(description = "Имена файлов через запятую", example = "a.csv,b.csv")
            @RequestParam(required = false) String names,
            @Parameter(description = "Параллельная загрузка", example = "true")
            @RequestParam(defaultValue = "true") boolean parallel) {
        log.info("HTTP batch thread={} parallel={}", Thread.currentThread().getName(), parallel);
        List<String> fileNames = parseNames(names);
        return storedReportService.fetchBatchAsync(fileNames, parallel).thenApply(ResponseEntity::ok);
    }

    @GetMapping("/{fileName:.+}")
    @Operation(summary = "Один разобранный CSV-отчет")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Отчет разобран"),
            @ApiResponse(responseCode = "404", description = "Файл не найден",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "Хранилище недоступно",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "504", description = "Таймаут ожидания",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public CompletableFuture<ResponseEntity<StoredReportResponse>> getOne(
            @Parameter(description = "Имя файла в MinIO", example = "report-contracts-20261128-120000.csv")
            @PathVariable String fileName) {
        log.info("HTTP getOne thread={} fileName={}", Thread.currentThread().getName(), fileName);
        return storedReportService.fetchAsync(fileName).thenApply(ResponseEntity::ok);
    }

    private static List<String> parseNames(String names) {
        if (names == null || names.isBlank()) {
            throw new InvalidBatchRequestException("Параметр names обязателен и не должен быть пустым");
        }
        return Arrays.stream(names.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}
