package ru.rvip.report.csv;

import org.junit.jupiter.api.Test;
import ru.rvip.report.dto.ReportItem;
import ru.rvip.report.dto.ReportStatus;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class CsvReportBuilderTest {

    private final CsvReportBuilder builder = new CsvReportBuilder();

    @Test
    void buildsUtf8BomCsvWithSemicolonAndRussianHeader() {
        ReportItem item = new ReportItem(
                1L,
                "ДГ-1",
                "ООО \"Ромашка\"",
                "7707083893",
                null,
                "Иванова Анна",
                ReportStatus.ACTIVE,
                LocalDate.of(2024, 2, 1),
                null,
                10
        );

        byte[] csv = builder.build(List.of(item));
        String text = new String(csv, StandardCharsets.UTF_8);

        assertTrue(csv[0] == (byte) 0xEF && csv[1] == (byte) 0xBB && csv[2] == (byte) 0xBF);
        assertTrue(text.contains("Номер договора;Контрагент;Менеджер;Статус;Дата открытия;Дата закрытия;Срок (дней)"));
        assertTrue(text.contains("ДГ-1"));
        assertTrue(text.contains("ACTIVE"));
    }
}
