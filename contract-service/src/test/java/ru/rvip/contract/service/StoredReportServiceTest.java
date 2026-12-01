package ru.rvip.contract.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.rvip.contract.client.FileStorageClient;
import ru.rvip.contract.csv.StoredCsvParser;
import ru.rvip.contract.dto.ContractReportResponse;
import ru.rvip.contract.dto.stored.BatchItemStatus;
import ru.rvip.contract.dto.stored.BatchStoredReportResponse;
import ru.rvip.contract.dto.stored.LatestStoredReportResponse;
import ru.rvip.contract.dto.stored.StoredFileInfo;
import ru.rvip.contract.dto.stored.StoredReportResponse;
import ru.rvip.contract.exception.AsyncTimeoutException;
import ru.rvip.contract.exception.StoredReportNotFoundException;
import ru.rvip.contract.metrics.ContractMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StoredReportServiceTest {

    @Mock
    private FileStorageClient fileStorageClient;

    @Mock
    private ContractService contractService;

    private ExecutorService executor;
    private StoredReportService service;

    @BeforeEach
    void setUp() {
        executor = Executors.newFixedThreadPool(4, r -> {
            Thread thread = new Thread(r);
            thread.setName("report-async-test");
            return thread;
        });
        ContractMetrics contractMetrics = new ContractMetrics(new SimpleMeterRegistry(), null);
        service = new StoredReportService(
                fileStorageClient,
                new StoredCsvParser(),
                contractService,
                executor,
                contractMetrics,
                1
        );
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    void fetchAsyncParsesCsvWithBom() {
        String csv = "\uFEFFНомер договора;Контрагент;Менеджер;Статус;Дата открытия;Дата закрытия;Срок (дней)\n"
                + "DG-1;ООО;Иванов;ACTIVE;2026-01-01;;10\n";
        when(fileStorageClient.downloadFile("a.csv")).thenReturn(csv.getBytes(StandardCharsets.UTF_8));

        StoredReportResponse report = service.fetchAsync("a.csv").join();

        assertEquals("a.csv", report.fileName());
        assertEquals(1, report.rowsCount());
        assertEquals("Номер договора", report.header().get(0));
        assertEquals("DG-1", report.rows().get(0).get(0));
        assertTrue(report.durationMs() >= 0);
        assertNotNull(report.fetchedAt());
    }

    @Test
    void batchNotFoundDoesNotFailOthers() {
        String csv = "\uFEFFНомер договора;Контрагент\nDG-1;ООО\n";
        when(fileStorageClient.downloadFile("ok.csv")).thenReturn(csv.getBytes(StandardCharsets.UTF_8));
        when(fileStorageClient.downloadFile("missing.csv"))
                .thenThrow(new StoredReportNotFoundException("нет файла"));

        BatchStoredReportResponse batch = service.fetchBatchAsync(List.of("ok.csv", "missing.csv"), true).join();

        assertEquals("parallel", batch.mode());
        assertEquals(2, batch.items().size());
        assertEquals(BatchItemStatus.OK, batch.items().get(0).status());
        assertEquals(BatchItemStatus.NOT_FOUND, batch.items().get(1).status());
        assertTrue(batch.totalDurationMs() >= 0);
    }

    @Test
    void timeoutBecomesAsyncTimeoutException() {
        when(fileStorageClient.downloadFile(anyString())).thenAnswer(invocation -> {
            Thread.sleep(1500);
            return "x".getBytes(StandardCharsets.UTF_8);
        });

        CompletionException error = assertThrows(CompletionException.class,
                () -> service.fetchAsync("slow.csv").join());
        assertTrue(StoredReportService.unwrap(error) instanceof AsyncTimeoutException);
    }

    @Test
    void latestCombinesReportAndSummary() {
        OffsetDateTime newer = OffsetDateTime.parse("2026-11-28T12:00:00Z");
        OffsetDateTime older = OffsetDateTime.parse("2026-11-27T12:00:00Z");
        when(fileStorageClient.listFiles()).thenReturn(List.of(
                new StoredFileInfo("old.csv", 10, older),
                new StoredFileInfo("new.csv", 20, newer)
        ));
        String csv = "\uFEFFНомер договора;Контрагент\nDG-9;ООО\n";
        when(fileStorageClient.downloadFile("new.csv")).thenReturn(csv.getBytes(StandardCharsets.UTF_8));
        when(contractService.report()).thenReturn(new ContractReportResponse(3, 2, 5));

        LatestStoredReportResponse latest = service.latestAsync().join();

        assertEquals("new.csv", latest.report().fileName());
        assertEquals(1, latest.report().rowsCount());
        assertEquals(5, latest.currentSummary().total());
        assertEquals(3, latest.currentSummary().active());
    }
}
