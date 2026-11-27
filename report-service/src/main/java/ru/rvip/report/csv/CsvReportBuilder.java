package ru.rvip.report.csv;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.springframework.stereotype.Component;
import ru.rvip.report.dto.ReportItem;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
public class CsvReportBuilder {

    private static final byte[] UTF8_BOM = new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    private static final String[] HEADER = {
            "Номер договора",
            "Контрагент",
            "Менеджер",
            "Статус",
            "Дата открытия",
            "Дата закрытия",
            "Срок (дней)"
    };

    public byte[] build(List<ReportItem> items) {
        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            output.write(UTF8_BOM);
            CSVFormat format = CSVFormat.DEFAULT.builder()
                    .setDelimiter(';')
                    .setHeader(HEADER)
                    .setRecordSeparator("\n")
                    .build();
            try (OutputStreamWriter writer = new OutputStreamWriter(output, StandardCharsets.UTF_8);
                 CSVPrinter printer = new CSVPrinter(writer, format)) {
                for (ReportItem item : items) {
                    printer.printRecord(
                            item.contractNumber(),
                            item.counterpartyName(),
                            item.managerName(),
                            item.status() == null ? "" : item.status().name(),
                            item.openedAt(),
                            item.closedAt() == null ? "" : item.closedAt(),
                            item.durationDays()
                    );
                }
                printer.flush();
            }
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Не удалось сформировать CSV", exception);
        }
    }
}
