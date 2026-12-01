package ru.rvip.contract.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import ru.rvip.contract.exception.GlobalExceptionHandler;
import ru.rvip.contract.sort.ContractSortRow;
import ru.rvip.contract.sort.ContractSortService;
import ru.rvip.contract.sort.SortDemoResponse;
import ru.rvip.contract.sort.SortedContractsResponse;
import ru.rvip.parallelsort.ParallelMergeSort;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ContractSortControllerTest {

    private MockMvc mockMvc;
    private ContractSortService contractSortService;

    @BeforeEach
    void setUp() {
        contractSortService = mock(ContractSortService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new ContractSortController(contractSortService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void sortedReturnsLimitedOrderedItems() throws Exception {
        List<ContractSortRow> rows = List.of(
                new ContractSortRow(1L, "A", "A", "1", "M", "ACTIVE", LocalDate.of(2024, 1, 1), null),
                new ContractSortRow(2L, "B", "B", "2", "M", "ACTIVE", LocalDate.of(2024, 2, 1), null)
        );
        when(contractSortService.sorted(eq("openedAt"), eq("asc"), eq(4), eq(1), isNull(), eq(false)))
                .thenReturn(new SortedContractsResponse(rows.subList(0, 1), 2, 1, "openedAt", "asc", 4, 4, 1.25, 0.5, 2.0, null));

        mockMvc.perform(get("/api/contracts/sorted")
                        .param("sortBy", "openedAt")
                        .param("order", "asc")
                        .param("threads", "4")
                        .param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.returned").value(1))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(1))
                .andExpect(jsonPath("$.sortDurationMs").value(1.25))
                .andExpect(jsonPath("$.effectiveThreads").value(4));
    }

    @Test
    void unknownSortByAndZeroThreadsAreBadRequest() throws Exception {
        when(contractSortService.sorted(eq("foo"), any(), any(), any(), any(), anyBoolean()))
                .thenThrow(new ru.rvip.contract.exception.InvalidSortException("Неизвестный sortBy: foo"));
        when(contractSortService.sorted(any(), any(), eq(0), any(), any(), anyBoolean()))
                .thenThrow(new ru.rvip.contract.exception.InvalidSortException("threads должен быть от 1 до 64"));

        mockMvc.perform(get("/api/contracts/sorted").param("sortBy", "foo"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
        mockMvc.perform(get("/api/contracts/sorted").param("threads", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("threads должен быть от 1 до 64"));
    }

    @Test
    void demoReproducesAssignmentExample() throws Exception {
        var result = ParallelMergeSort.sort(List.of(3, 2, 6, 9, 2, 3, 5, 8, 2, 1, 11), Comparator.naturalOrder(), 5, true);
        when(contractSortService.demo("3,2,6,9,2,3,5,8,2,1,11", 5))
                .thenReturn(new SortDemoResponse(List.of(3, 2, 6, 9, 2, 3, 5, 8, 2, 1, 11), 5, result.rounds(), result.sorted(), 0.1));

        mockMvc.perform(get("/api/contracts/sorted/demo")
                        .param("ids", "3,2,6,9,2,3,5,8,2,1,11")
                        .param("threads", "5")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sorted[0]").value(1))
                .andExpect(jsonPath("$.sorted[10]").value(11))
                .andExpect(jsonPath("$.rounds.length()").value(4))
                .andExpect(jsonPath("$.rounds[0].threads").value(5))
                .andExpect(jsonPath("$.rounds[1].threads").value(3))
                .andExpect(jsonPath("$.rounds[2].threads").value(2))
                .andExpect(jsonPath("$.rounds[3].threads").value(1));
    }

    @Test
    void threadsOneAndEightKeepSameOrder() {
        List<ContractSortRow> rows = List.of(
                new ContractSortRow(2L, "B", "B", "2", "M", "CLOSED", LocalDate.of(2020, 5, 1), LocalDate.of(2021, 1, 1)),
                new ContractSortRow(1L, "A", "A", "1", "M", "ACTIVE", LocalDate.of(2022, 1, 1), null),
                new ContractSortRow(3L, "C", "C", "3", "M", "ACTIVE", LocalDate.of(2019, 1, 1), null)
        );
        Comparator<ContractSortRow> comparator = ContractSortService.comparator("closedAt", false);
        List<Long> one = ParallelMergeSort.sort(rows, comparator, 1).sorted().stream().map(ContractSortRow::id).toList();
        List<Long> eight = ParallelMergeSort.sort(rows, comparator, 8).sorted().stream().map(ContractSortRow::id).toList();
        assertEquals(eight, one);
        assertEquals(List.of(2L, 1L, 3L), one);
    }
}
