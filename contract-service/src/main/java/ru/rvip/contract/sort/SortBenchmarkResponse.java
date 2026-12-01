package ru.rvip.contract.sort;

import java.util.List;

public record SortBenchmarkResponse(
        int count,
        int availableProcessors,
        double baselineSequentialMs,
        List<SortBenchmarkRow> results
) {
}
