package ru.rvip.report.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.rvip.common.messaging.ReportFileMessage;
import ru.rvip.report.client.ContractItem;
import ru.rvip.report.client.ContractPage;
import ru.rvip.report.client.ContractsClient;
import ru.rvip.report.csv.CsvReportBuilder;
import ru.rvip.report.dto.ReportExportResponse;
import ru.rvip.report.dto.ReportItem;
import ru.rvip.report.dto.ReportPageResponse;
import ru.rvip.report.dto.ReportStatus;
import ru.rvip.report.dto.ReportSummaryResponse;
import ru.rvip.report.mapper.ReportMapper;
import ru.rvip.report.messaging.ReportFilePublisher;
import ru.rvip.report.metrics.ReportMetrics;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReportServiceTest {

    @Mock
    private ContractsClient contractsClient;

    @Mock
    private ReportMapper reportMapper;

    @Mock
    private CsvReportBuilder csvReportBuilder;

    @Mock
    private ReportFilePublisher reportFilePublisher;

    private ReportMetrics reportMetrics;
    private ReportService reportService;

    @BeforeEach
    void setUp() {
        reportMetrics = new ReportMetrics(new SimpleMeterRegistry());
        reportService = new ReportService(
                contractsClient, reportMapper, csvReportBuilder, reportFilePublisher, reportMetrics);
    }

    @Test
    void findContractsMapsPageFromContractService() {
        LocalDate today = LocalDate.now();
        ContractItem item = new ContractItem(1L, "ДГ-1", "ООО", "7707083893", null,
                "Иванова", ReportStatus.ACTIVE, today, null);
        when(contractsClient.fetchContracts(ReportStatus.ACTIVE, "Иванова", null, null, 0, 20))
                .thenReturn(new ContractPage(List.of(item), 1, 0, 20));
        when(reportMapper.toItem(item, today)).thenReturn(new ReportItem(
                1L, "ДГ-1", "ООО", "7707083893", null, "Иванова", ReportStatus.ACTIVE, today, null, 0));

        ReportPageResponse page = reportService.findContracts(ReportStatus.ACTIVE, "Иванова", null, null, 0, 20);

        assertEquals(1, page.total());
        assertEquals(0, page.items().get(0).durationDays());
        verify(contractsClient).fetchContracts(ReportStatus.ACTIVE, "Иванова", null, null, 0, 20);
    }

    @Test
    void summaryComesFromContractService() {
        when(contractsClient.fetchSummary()).thenReturn(new ReportSummaryResponse(3, 2, 5));

        ReportSummaryResponse summary = reportService.summary();

        assertEquals(3, summary.active());
        assertEquals(2, summary.closed());
        assertEquals(5, summary.total());
    }

    @Test
    void exportPublishesQueuedMessage() {
        LocalDate today = LocalDate.now();
        ContractItem item = new ContractItem(1L, "ДГ-1", "ООО", "7707083893", null,
                "Иванова", ReportStatus.ACTIVE, today, null);
        ReportItem reportItem = new ReportItem(
                1L, "ДГ-1", "ООО", "7707083893", null, "Иванова", ReportStatus.ACTIVE, today, null, 0);
        when(contractsClient.fetchContracts(null, null, null, null, 0, 100))
                .thenReturn(new ContractPage(List.of(item), 1, 0, 100));
        when(reportMapper.toItem(item, today)).thenReturn(reportItem);
        when(csvReportBuilder.build(anyList())).thenReturn("csv".getBytes());

        ReportExportResponse exported = reportService.exportContracts(null, null, null, null);

        assertEquals("QUEUED", exported.status());
        assertEquals(1, exported.rowsCount());
        assertTrue(exported.downloadUrl().startsWith("/api/files/"));
        ArgumentCaptor<ReportFileMessage> captor = ArgumentCaptor.forClass(ReportFileMessage.class);
        verify(reportFilePublisher).publish(captor.capture());
        assertEquals(exported.messageId(), captor.getValue().messageId());
        assertEquals(exported.fileName(), captor.getValue().fileName());
    }
}
