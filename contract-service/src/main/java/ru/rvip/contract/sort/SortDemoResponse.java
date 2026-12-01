package ru.rvip.contract.sort;

import ru.rvip.parallelsort.RoundInfo;

import java.util.List;

public record SortDemoResponse(
        List<Integer> input,
        int threads,
        List<RoundInfo> rounds,
        List<Integer> sorted,
        double sortDurationMs
) {
}
