package ru.rvip.report.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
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

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReportService {

    private static final int EXPORT_PAGE_SIZE = 100;
    private static final DateTimeFormatter FILE_TS = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final ContractsClient contractsClient;
    private final ReportMapper reportMapper;
    private final CsvReportBuilder csvReportBuilder;
    private final ReportFilePublisher reportFilePublisher;
    private final ReportMetrics reportMetrics;

    public ReportPageResponse findContracts(ReportStatus status,
                                             String managerName,
                                             LocalDate openedFrom,
                                             LocalDate openedTo,
                                             int page,
                                             int limit) {
        ContractPage source = contractsClient.fetchContracts(status, managerName, openedFrom, openedTo, page, limit);
        LocalDate today = LocalDate.now();
        List<ReportItem> items = source.items() == null
                ? List.of()
                : source.items().stream().map(item -> reportMapper.toItem(item, today)).toList();
        log.info("Отчет собран: status={}, page={}, limit={}, total={}", status, page, limit, source.total());
        return new ReportPageResponse(items, source.total(), source.page(), source.limit());
    }

    public ReportSummaryResponse summary() {
        ReportSummaryResponse summary = contractsClient.fetchSummary();
        log.info("Сводка получена: active={}, closed={}, total={}", summary.active(), summary.closed(), summary.total());
        return summary;
    }

    public ReportExportResponse exportContracts(ReportStatus status,
                                                 String managerName,
                                                 LocalDate openedFrom,
                                                 LocalDate openedTo) {
        var sample = reportMetrics.startExport();
        try {
            List<ReportItem> items = loadAll(status, managerName, openedFrom, openedTo);
            byte[] csv = csvReportBuilder.build(items);
            String fileName = "report-contracts-" + FILE_TS.format(LocalDateTime.now()) + ".csv";
            String messageId = UUID.randomUUID().toString();
            ReportFileMessage message = new ReportFileMessage(
                    messageId,
                    fileName,
                    "text/csv",
                    new String(csv, StandardCharsets.UTF_8),
                    items.size(),
                    OffsetDateTime.now(ZoneOffset.UTC).toString()
            );
            reportFilePublisher.publish(message);
            reportMetrics.recordExportQueued(sample);
            log.info("Экспорт поставлен в очередь: messageId={}, file={}, rows={}", messageId, fileName, items.size());
            return new ReportExportResponse(
                    messageId,
                    fileName,
                    items.size(),
                    "QUEUED",
                    "/api/files/" + fileName
            );
        } catch (RuntimeException exception) {
            reportMetrics.recordExportFailed(sample);
            throw exception;
        }
    }

    private List<ReportItem> loadAll(ReportStatus status,
                                     String managerName,
                                     LocalDate openedFrom,
                                     LocalDate openedTo) {
        LocalDate today = LocalDate.now();
        List<ReportItem> items = new ArrayList<>();
        int page = 0;
        long total = Long.MAX_VALUE;
        while ((long) page * EXPORT_PAGE_SIZE < total) {
            ContractPage source = contractsClient.fetchContracts(
                    status, managerName, openedFrom, openedTo, page, EXPORT_PAGE_SIZE);
            total = source.total();
            List<ContractItem> pageItems = source.items() == null ? List.of() : source.items();
            if (pageItems.isEmpty()) {
                break;
            }
            for (ContractItem item : pageItems) {
                items.add(reportMapper.toItem(item, today));
            }
            page++;
        }
        return items;
    }
}
