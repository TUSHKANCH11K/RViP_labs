package ru.rvip.contract.sort;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import ru.rvip.contract.exception.InvalidSortException;
import ru.rvip.contract.metrics.ContractMetrics;
import ru.rvip.parallelsort.ParallelMergeSort;
import ru.rvip.parallelsort.SortResult;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class ContractSortService {

    private static final Logger log = LoggerFactory.getLogger(ContractSortService.class);
    private static final int BATCH = 5_000;
    private static final int[] INN_WEIGHTS = {2, 4, 10, 3, 5, 9, 4, 6, 8};
    private static final Set<String> SORT_FIELDS = Set.of(
            "id", "contractnumber", "counterpartyname", "managername", "status", "openedat", "closedat");

    private final JdbcTemplate jdbcTemplate;
    private final ContractMetrics contractMetrics;

    public ContractSortService(JdbcTemplate jdbcTemplate, ContractMetrics contractMetrics) {
        this.jdbcTemplate = jdbcTemplate;
        this.contractMetrics = contractMetrics;
    }

    public SortedContractsResponse sorted(String sortBy, String order, Integer threads, Integer limit,
                                          String status, boolean trace) {
        long totalStarted = System.nanoTime();
        String field = normalizeSortBy(sortBy == null ? "id" : sortBy);
        boolean descending = normalizeOrder(order == null ? "asc" : order);
        int requestedThreads = threads == null ? Runtime.getRuntime().availableProcessors() : threads;
        int returnedLimit = limit == null ? 100 : limit;
        validateThreads(requestedThreads);
        if (returnedLimit < 1 || returnedLimit > 5_000) {
            throw new InvalidSortException("limit должен быть от 1 до 5000");
        }
        String statusFilter = normalizeStatus(status);

        long loadStarted = System.nanoTime();
        List<ContractSortRow> rows = load(statusFilter);
        long loadNanos = System.nanoTime() - loadStarted;

        boolean withTrace = trace && rows.size() <= 100;
        SortResult<ContractSortRow> result = ParallelMergeSort.sort(
                rows, comparator(field, descending), requestedThreads, withTrace);
        contractMetrics.recordSort(requestedThreads, result.durationNanos());
        double sortMs = millis(result.durationNanos());
        log.info("Сортировка договоров: count={} requestedThreads={} effectiveThreads={} sortDurationMs={} traceId={}",
                rows.size(), result.requestedThreads(), result.effectiveThreads(), sortMs, MDC.get("traceId"));

        int returned = Math.min(returnedLimit, result.sorted().size());
        return new SortedContractsResponse(
                List.copyOf(result.sorted().subList(0, returned)),
                rows.size(),
                returned,
                field,
                descending ? "desc" : "asc",
                result.requestedThreads(),
                result.effectiveThreads(),
                sortMs,
                millis(loadNanos),
                millis(System.nanoTime() - totalStarted),
                withTrace ? result.rounds() : null
        );
    }

    public SortDemoResponse demo(String ids, int threads) {
        if (threads <= 0) {
            throw new InvalidSortException("threads должен быть положительным");
        }
        List<Integer> input = parseIds(ids);
        if (input.size() > 100) {
            throw new InvalidSortException("В demo не больше 100 чисел");
        }
        SortResult<Integer> result = ParallelMergeSort.sort(input, Comparator.naturalOrder(), threads, true);
        return new SortDemoResponse(input, threads, result.rounds(), result.sorted(), millis(result.durationNanos()));
    }

    public SortBenchmarkResponse benchmark(String threadsCsv, int repeat, String sortBy, String order) {
        if (repeat < 1 || repeat > 20) {
            throw new InvalidSortException("repeat должен быть от 1 до 20");
        }
        List<Integer> threadCounts = parseThreads(threadsCsv);
        String field = normalizeSortBy(sortBy == null ? "openedAt" : sortBy);
        boolean descending = normalizeOrder(order == null ? "asc" : order);
        Comparator<ContractSortRow> comparator = comparator(field, descending);

        List<ContractSortRow> rows = load(null);
        ParallelMergeSort.sort(rows, comparator, threadCounts.get(0));
        ParallelMergeSort.sort(rows, comparator, threadCounts.get(0));

        List<ContractSortRow> baselineCopy = new ArrayList<>(rows);
        long baselineStarted = System.nanoTime();
        Collections.sort(baselineCopy, comparator);
        double baselineMs = millis(System.nanoTime() - baselineStarted);

        List<SortBenchmarkRow> raw = new ArrayList<>();
        Double oneThreadMedian = null;
        for (int threadCount : threadCounts) {
            List<Double> samples = new ArrayList<>(repeat);
            int effective = 0;
            for (int i = 0; i < repeat; i++) {
                SortResult<ContractSortRow> result = ParallelMergeSort.sort(rows, comparator, threadCount);
                samples.add(millis(result.durationNanos()));
                effective = result.effectiveThreads();
                contractMetrics.recordSort(threadCount, result.durationNanos());
            }
            Collections.sort(samples);
            double median = median(samples);
            if (threadCount == 1) {
                oneThreadMedian = median;
            }
            double sum = 0;
            for (double sample : samples) {
                sum += sample;
            }
            raw.add(new SortBenchmarkRow(
                    threadCount,
                    effective,
                    samples.get(0),
                    median,
                    round3(sum / samples.size()),
                    null));
        }
        List<SortBenchmarkRow> results = new ArrayList<>(raw.size());
        for (SortBenchmarkRow row : raw) {
            Double speedup = null;
            if (oneThreadMedian != null && row.medianMs() > 0) {
                speedup = round3(oneThreadMedian / row.medianMs());
            }
            results.add(new SortBenchmarkRow(
                    row.threads(), row.effectiveThreads(), row.minMs(), row.medianMs(), row.avgMs(), speedup));
        }
        log.info("Benchmark сортировки: count={} threads={} repeat={} traceId={}",
                rows.size(), threadsCsv, repeat, MDC.get("traceId"));
        return new SortBenchmarkResponse(rows.size(), Runtime.getRuntime().availableProcessors(), baselineMs, results);
    }

    public SeedResponse seed(int count) {
        if (count < 1 || count > 1_000_000) {
            throw new InvalidSortException("count должен быть от 1 до 1000000");
        }
        long started = System.nanoTime();
        long next = jdbcTemplate.queryForObject(
                "SELECT COALESCE(MAX(CAST(SUBSTRING(contract_number FROM 5) AS BIGINT)), 0) "
                        + "FROM contracts WHERE contract_number LIKE 'GEN-%'",
                Long.class);
        long from = next + 1;
        for (long offset = 0; offset < count; offset += BATCH) {
            int batchSize = (int) Math.min(BATCH, count - offset);
            long batchFrom = from + offset;
            jdbcTemplate.batchUpdate(
                    "INSERT INTO contracts (contract_number, counterparty_name, counterparty_inn, "
                            + "counterparty_contact, manager_name, status, opened_at, closed_at) "
                            + "VALUES (?, ?, ?, NULL, ?, ?, ?, ?)",
                    new SeedBatch(batchFrom, batchSize));
        }
        long durationMs = (System.nanoTime() - started) / 1_000_000;
        log.info("Сгенерированы тестовые договоры: inserted={} durationMs={} traceId={}",
                count, durationMs, MDC.get("traceId"));
        return new SeedResponse(count, durationMs);
    }

    public SeedDeleteResponse deleteSeed() {
        int deleted = jdbcTemplate.update("DELETE FROM contracts WHERE contract_number LIKE 'GEN-%'");
        log.info("Удалены тестовые договоры: deleted={} traceId={}", deleted, MDC.get("traceId"));
        return new SeedDeleteResponse(deleted);
    }

    private List<ContractSortRow> load(String status) {
        if (status == null) {
            return jdbcTemplate.query(
                    "SELECT id, contract_number, counterparty_name, counterparty_inn, manager_name, status, opened_at, closed_at FROM contracts",
                    (rs, rowNum) -> mapRow(rs));
        }
        return jdbcTemplate.query(
                "SELECT id, contract_number, counterparty_name, counterparty_inn, manager_name, status, opened_at, closed_at "
                        + "FROM contracts WHERE status = ?",
                (rs, rowNum) -> mapRow(rs),
                status);
    }

    private static ContractSortRow mapRow(java.sql.ResultSet rs) throws SQLException {
        Date closed = rs.getDate("closed_at");
        return new ContractSortRow(
                rs.getLong("id"),
                rs.getString("contract_number"),
                rs.getString("counterparty_name"),
                rs.getString("counterparty_inn"),
                rs.getString("manager_name"),
                rs.getString("status"),
                rs.getDate("opened_at").toLocalDate(),
                closed == null ? null : closed.toLocalDate());
    }

    public static Comparator<ContractSortRow> comparator(String field, boolean descending) {
        Comparator<ContractSortRow> comparator = switch (field) {
            case "id" -> Comparator.comparing(ContractSortRow::id, Comparator.nullsLast(Comparator.naturalOrder()));
            case "contractNumber" -> Comparator.comparing(ContractSortRow::contractNumber, Comparator.nullsLast(Comparator.naturalOrder()));
            case "counterpartyName" -> Comparator.comparing(ContractSortRow::counterpartyName, Comparator.nullsLast(Comparator.naturalOrder()));
            case "managerName" -> Comparator.comparing(ContractSortRow::managerName, Comparator.nullsLast(Comparator.naturalOrder()));
            case "status" -> Comparator.comparing(ContractSortRow::status, Comparator.nullsLast(Comparator.naturalOrder()));
            case "openedAt" -> Comparator.comparing(ContractSortRow::openedAt, Comparator.nullsLast(Comparator.naturalOrder()));
            case "closedAt" -> Comparator.comparing(ContractSortRow::closedAt, Comparator.nullsLast(Comparator.naturalOrder()));
            default -> throw new InvalidSortException("Неизвестный sortBy: " + field);
        };
        if (!descending) {
            return comparator;
        }
        Comparator<ContractSortRow> reversed = switch (field) {
            case "id" -> Comparator.comparing(ContractSortRow::id, Comparator.nullsLast(Comparator.reverseOrder()));
            case "contractNumber" -> Comparator.comparing(ContractSortRow::contractNumber, Comparator.nullsLast(Comparator.reverseOrder()));
            case "counterpartyName" -> Comparator.comparing(ContractSortRow::counterpartyName, Comparator.nullsLast(Comparator.reverseOrder()));
            case "managerName" -> Comparator.comparing(ContractSortRow::managerName, Comparator.nullsLast(Comparator.reverseOrder()));
            case "status" -> Comparator.comparing(ContractSortRow::status, Comparator.nullsLast(Comparator.reverseOrder()));
            case "openedAt" -> Comparator.comparing(ContractSortRow::openedAt, Comparator.nullsLast(Comparator.reverseOrder()));
            case "closedAt" -> Comparator.comparing(ContractSortRow::closedAt, Comparator.nullsLast(Comparator.reverseOrder()));
            default -> throw new InvalidSortException("Неизвестный sortBy: " + field);
        };
        return reversed;
    }

    private static String normalizeSortBy(String sortBy) {
        String key = sortBy.replace("_", "").toLowerCase(Locale.ROOT);
        if (!SORT_FIELDS.contains(key)) {
            throw new InvalidSortException("Неизвестный sortBy: " + sortBy);
        }
        return switch (key) {
            case "contractnumber" -> "contractNumber";
            case "counterpartyname" -> "counterpartyName";
            case "managername" -> "managerName";
            case "openedat" -> "openedAt";
            case "closedat" -> "closedAt";
            default -> key;
        };
    }

    private static boolean normalizeOrder(String order) {
        if ("asc".equalsIgnoreCase(order)) {
            return false;
        }
        if ("desc".equalsIgnoreCase(order)) {
            return true;
        }
        throw new InvalidSortException("order должен быть asc или desc");
    }

    private static void validateThreads(int threads) {
        if (threads < 1 || threads > 64) {
            throw new InvalidSortException("threads должен быть от 1 до 64");
        }
    }

    private static String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        if (!"ACTIVE".equalsIgnoreCase(status) && !"CLOSED".equalsIgnoreCase(status)) {
            throw new InvalidSortException("status должен быть ACTIVE или CLOSED");
        }
        return status.toUpperCase(Locale.ROOT);
    }

    private static List<Integer> parseIds(String ids) {
        if (ids == null || ids.isBlank()) {
            throw new InvalidSortException("Параметр ids обязателен");
        }
        String[] parts = ids.split(",");
        List<Integer> values = new ArrayList<>(parts.length);
        for (String part : parts) {
            try {
                values.add(Integer.valueOf(part.trim()));
            } catch (NumberFormatException exception) {
                throw new InvalidSortException("ids должен содержать целые числа");
            }
        }
        return values;
    }

    private static List<Integer> parseThreads(String csv) {
        if (csv == null || csv.isBlank()) {
            throw new InvalidSortException("Параметр threads обязателен");
        }
        String[] parts = csv.split(",");
        if (parts.length > 10) {
            throw new InvalidSortException("Не больше 10 значений threads");
        }
        List<Integer> values = new ArrayList<>(parts.length);
        for (String part : parts) {
            int value;
            try {
                value = Integer.parseInt(part.trim());
            } catch (NumberFormatException exception) {
                throw new InvalidSortException("threads должен содержать целые числа");
            }
            validateThreads(value);
            values.add(value);
        }
        return values;
    }

    static double millis(long nanos) {
        return round3(nanos / 1_000_000d);
    }

    private static double round3(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).doubleValue();
    }

    private static double median(List<Double> sorted) {
        int size = sorted.size();
        if (size % 2 == 1) {
            return sorted.get(size / 2);
        }
        return round3((sorted.get(size / 2 - 1) + sorted.get(size / 2)) / 2);
    }

    static String inn(long sequence) {
        int[] digits = new int[10];
        long value = sequence;
        for (int i = 8; i >= 0; i--) {
            digits[i] = (int) (value % 10);
            value /= 10;
        }
        if (digits[0] == 0) {
            digits[0] = 1;
        }
        int sum = 0;
        for (int i = 0; i < 9; i++) {
            sum += INN_WEIGHTS[i] * digits[i];
        }
        digits[9] = (sum % 11) % 10;
        StringBuilder builder = new StringBuilder(10);
        for (int digit : digits) {
            builder.append(digit);
        }
        return builder.toString();
    }

    private static final class SeedBatch implements BatchPreparedStatementSetter {
        private final long from;
        private final int size;
        private final LocalDate today = LocalDate.now();
        private final long daySpan;

        private SeedBatch(long from, int size) {
            this.from = from;
            this.size = size;
            this.daySpan = ChronoUnit.DAYS.between(today.minusYears(5), today);
        }

        @Override
        public void setValues(PreparedStatement ps, int index) throws SQLException {
            long number = from + index;
            ThreadLocalRandom random = ThreadLocalRandom.current();
            LocalDate opened = today.minusYears(5).plusDays(random.nextLong(daySpan + 1));
            boolean closed = random.nextInt(100) < 30;
            LocalDate closedAt = null;
            String status = "ACTIVE";
            if (closed) {
                status = "CLOSED";
                long room = ChronoUnit.DAYS.between(opened, today);
                closedAt = room <= 0 ? opened.plusDays(1) : opened.plusDays(1 + random.nextLong(room));
            }
            int manager = (int) ((number - 1) % 20) + 1;
            ps.setString(1, String.format("GEN-%06d", number));
            ps.setString(2, "Тестовая организация " + number);
            ps.setString(3, inn(number));
            ps.setString(4, "Тестовый менеджер " + manager);
            ps.setString(5, status);
            ps.setDate(6, Date.valueOf(opened));
            if (closedAt == null) {
                ps.setNull(7, java.sql.Types.DATE);
            } else {
                ps.setDate(7, Date.valueOf(closedAt));
            }
        }

        @Override
        public int getBatchSize() {
            return size;
        }
    }
}
