package ru.rvip.contract.sort;

import com.fasterxml.jackson.annotation.JsonInclude;
import ru.rvip.parallelsort.RoundInfo;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record SortedContractsResponse(
        List<ContractSortRow> items,
        int count,
        int returned,
        String sortBy,
        String order,
        int requestedThreads,
        int effectiveThreads,
        double sortDurationMs,
        double loadDurationMs,
        double totalDurationMs,
        List<RoundInfo> rounds
) {
}
