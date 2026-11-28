package ru.rvip.contract.csv;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Component
public class StoredCsvParser {

    private static final int MAX_ROWS = 50;

    public ParsedCsv parse(byte[] content) {
        String text = new String(content, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        try (CSVParser parser = CSVFormat.DEFAULT.builder()
                .setDelimiter(';')
                .setHeader()
                .setSkipHeaderRecord(true)
                .setIgnoreEmptyLines(true)
                .setTrim(true)
                .build()
                .parse(new StringReader(text))) {
            List<String> header = new ArrayList<>(parser.getHeaderNames());
            List<List<String>> rows = new ArrayList<>();
            int total = 0;
            for (CSVRecord record : parser) {
                total++;
                if (rows.size() < MAX_ROWS) {
                    List<String> row = new ArrayList<>(header.size());
                    for (int i = 0; i < header.size(); i++) {
                        row.add(record.isSet(i) ? record.get(i) : "");
                    }
                    rows.add(List.copyOf(row));
                }
            }
            return new ParsedCsv(List.copyOf(header), List.copyOf(rows), total);
        } catch (IOException exception) {
            throw new IllegalStateException("Не удалось разобрать CSV", exception);
        }
    }

    public record ParsedCsv(List<String> header, List<List<String>> rows, int rowsCount) {
    }
}
