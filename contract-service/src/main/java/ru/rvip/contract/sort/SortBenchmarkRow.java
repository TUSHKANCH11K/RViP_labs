package ru.rvip.contract.sort;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record SortBenchmarkRow(
        int threads,
        int effectiveThreads,
        double minMs,
        double medianMs,
        double avgMs,
        Double speedupVsOneThread
) {
}
