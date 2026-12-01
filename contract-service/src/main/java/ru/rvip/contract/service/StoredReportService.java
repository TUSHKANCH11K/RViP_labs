package ru.rvip.contract.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import ru.rvip.contract.client.FileStorageClient;
import ru.rvip.contract.config.AsyncConfig;
import ru.rvip.contract.csv.StoredCsvParser;
import ru.rvip.contract.dto.ContractReportResponse;
import ru.rvip.contract.dto.stored.BatchItemStatus;
import ru.rvip.contract.dto.stored.BatchStoredReportItem;
import ru.rvip.contract.dto.stored.BatchStoredReportResponse;
import ru.rvip.contract.dto.stored.LatestStoredReportResponse;
import ru.rvip.contract.dto.stored.StoredFileInfo;
import ru.rvip.contract.dto.stored.StoredReportResponse;
import ru.rvip.contract.exception.AsyncTimeoutException;
import ru.rvip.contract.exception.InvalidBatchRequestException;
import ru.rvip.contract.exception.StorageUnavailableException;
import ru.rvip.contract.exception.StoredReportNotFoundException;
import ru.rvip.contract.metrics.ContractMetrics;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Slf4j
@Service
public class StoredReportService {

    private static final int MAX_BATCH_NAMES = 10;

    private final FileStorageClient fileStorageClient;
    private final StoredCsvParser csvParser;
    private final ContractService contractService;
    private final Executor reportExecutor;
    private final ContractMetrics contractMetrics;
    private final long timeoutSeconds;

    public StoredReportService(FileStorageClient fileStorageClient,
                               StoredCsvParser csvParser,
                               ContractService contractService,
                               @Qualifier(AsyncConfig.REPORT_EXECUTOR) Executor reportExecutor,
                               ContractMetrics contractMetrics,
                               @Value("${app.stored-reports.timeout-seconds:15}") long timeoutSeconds) {
        this.fileStorageClient = fileStorageClient;
        this.csvParser = csvParser;
        this.contractService = contractService;
        this.reportExecutor = reportExecutor;
        this.contractMetrics = contractMetrics;
        this.timeoutSeconds = timeoutSeconds;
    }

    public CompletableFuture<List<StoredFileInfo>> listAsync() {
        return withTimeout(CompletableFuture.supplyAsync(() -> {
            log.info("listAsync start thread={}", Thread.currentThread().getName());
            List<StoredFileInfo> files = fileStorageClient.listFiles();
            log.info("listAsync done thread={} count={}", Thread.currentThread().getName(), files.size());
            return files;
        }, reportExecutor));
    }

    public CompletableFuture<StoredReportResponse> fetchAsync(String fileName) {
        return withTimeout(CompletableFuture.supplyAsync(() -> {
            log.info("fetchAsync download thread={} fileName={}", Thread.currentThread().getName(), fileName);
            long started = System.currentTimeMillis();
            byte[] content = fileStorageClient.downloadFile(fileName);
            return parseReport(fileName, content, started);
        }, reportExecutor).thenApply(report -> {
            log.info("fetchAsync parsed thread={} fileName={} rows={}",
                    Thread.currentThread().getName(), fileName, report.rowsCount());
            return report;
        }));
    }

    public CompletableFuture<LatestStoredReportResponse> latestAsync() {
        CompletableFuture<StoredReportResponse> reportFuture = listAsync().thenCompose(files -> {
            log.info("latestAsync select thread={} files={}", Thread.currentThread().getName(), files.size());
            StoredFileInfo latest = files.stream()
                    .max(Comparator.comparing(StoredFileInfo::lastModified,
                            Comparator.nullsFirst(Comparator.naturalOrder())))
                    .orElseThrow(() -> new StoredReportNotFoundException("В хранилище нет сохранённых отчетов"));
            return fetchAsync(latest.fileName());
        });

        CompletableFuture<ContractReportResponse> summaryFuture = CompletableFuture.supplyAsync(() -> {
            log.info("latestAsync summary thread={}", Thread.currentThread().getName());
            return contractService.report();
        }, reportExecutor);

        return withTimeout(reportFuture.thenCombine(summaryFuture, (report, summary) -> {
            log.info("latestAsync combine thread={}", Thread.currentThread().getName());
            return new LatestStoredReportResponse(report, summary);
        }));
    }

    public CompletableFuture<BatchStoredReportResponse> fetchBatchAsync(List<String> fileNames, boolean parallel) {
        List<String> names = normalizeNames(fileNames);
        long started = System.currentTimeMillis();
        String mode = parallel ? "parallel" : "sequential";

        CompletableFuture<List<BatchStoredReportItem>> itemsFuture;
        if (parallel) {
            List<CompletableFuture<BatchStoredReportItem>> futures = names.stream()
                    .map(this::fetchOneHandled)
                    .toList();
            itemsFuture = CompletableFuture
                    .allOf(futures.toArray(CompletableFuture[]::new))
                    .thenApply(ignored -> {
                        log.info("fetchBatchAsync allOf thread={}", Thread.currentThread().getName());
                        return futures.stream().map(CompletableFuture::join).toList();
                    });
        } else {
            CompletableFuture<List<BatchStoredReportItem>> chain =
                    CompletableFuture.completedFuture(new ArrayList<>());
            for (String name : names) {
                chain = chain.thenCompose(acc -> fetchOneHandled(name).thenApply(item -> {
                    log.info("fetchBatchAsync sequential step thread={} file={}",
                            Thread.currentThread().getName(), name);
                    acc.add(item);
                    return acc;
                }));
            }
            itemsFuture = chain;
        }

        return withTimeout(itemsFuture.thenApply(items -> {
            long durationMs = System.currentTimeMillis() - started;
            contractMetrics.recordStoredReportsFetch(mode, durationMs);
            return new BatchStoredReportResponse(mode, durationMs, List.copyOf(items));
        }));
    }

    private CompletableFuture<BatchStoredReportItem> fetchOneHandled(String fileName) {
        return fetchAsync(fileName).handle((report, error) -> {
            if (error == null) {
                return new BatchStoredReportItem(fileName, BatchItemStatus.OK, report, null);
            }
            Throwable cause = unwrap(error);
            log.warn("fetchBatch item failed thread={} file={} cause={}",
                    Thread.currentThread().getName(), fileName, cause.toString());
            if (cause instanceof StoredReportNotFoundException) {
                return new BatchStoredReportItem(fileName, BatchItemStatus.NOT_FOUND, null, cause.getMessage());
            }
            return new BatchStoredReportItem(
                    fileName,
                    BatchItemStatus.ERROR,
                    null,
                    cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage()
            );
        });
    }

    private StoredReportResponse parseReport(String fileName, byte[] content, long startedMs) {
        StoredCsvParser.ParsedCsv parsed = csvParser.parse(content);
        return new StoredReportResponse(
                fileName,
                content.length,
                parsed.rowsCount(),
                parsed.header(),
                parsed.rows(),
                OffsetDateTime.now(),
                System.currentTimeMillis() - startedMs
        );
    }

    private List<String> normalizeNames(List<String> fileNames) {
        if (fileNames == null || fileNames.isEmpty()) {
            throw new InvalidBatchRequestException("Параметр names обязателен и не должен быть пустым");
        }
        List<String> names = fileNames.stream()
                .map(String::trim)
                .filter(name -> !name.isEmpty())
                .toList();
        if (names.isEmpty()) {
            throw new InvalidBatchRequestException("Параметр names обязателен и не должен быть пустым");
        }
        if (names.size() > MAX_BATCH_NAMES) {
            throw new InvalidBatchRequestException("Можно запросить не более " + MAX_BATCH_NAMES + " файлов за раз");
        }
        return names;
    }

    private <T> CompletableFuture<T> withTimeout(CompletableFuture<T> future) {
        return future.orTimeout(timeoutSeconds, TimeUnit.SECONDS)
                .exceptionally(error -> {
                    throw wrapAsyncError(error);
                });
    }

    private RuntimeException wrapAsyncError(Throwable error) {
        Throwable cause = unwrap(error);
        if (cause instanceof TimeoutException) {
            return new AsyncTimeoutException("Превышено время ожидания ответа файлового хранилища", cause);
        }
        if (cause instanceof StoredReportNotFoundException
                || cause instanceof StorageUnavailableException
                || cause instanceof InvalidBatchRequestException
                || cause instanceof AsyncTimeoutException) {
            return cause instanceof RuntimeException runtime
                    ? runtime
                    : new CompletionException(cause);
        }
        if (cause instanceof RuntimeException runtime) {
            return runtime;
        }
        return new StorageUnavailableException("Ошибка асинхронной загрузки отчета", cause);
    }

    static Throwable unwrap(Throwable error) {
        Throwable current = error;
        while ((current instanceof CompletionException || current instanceof java.util.concurrent.ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }
}
