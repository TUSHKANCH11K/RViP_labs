package ru.rvip.contract.sort;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContractSortServiceTest {

    @Test
    void closedAtNullsStayLastAndThreadCountsMatch() {
        List<ContractSortRow> rows = List.of(
                row(3L, LocalDate.of(2024, 1, 2), LocalDate.of(2024, 2, 1)),
                row(1L, LocalDate.of(2024, 3, 1), null),
                row(2L, LocalDate.of(2024, 1, 1), LocalDate.of(2024, 1, 5)),
                row(4L, LocalDate.of(2024, 1, 1), null)
        );
        Comparator<ContractSortRow> asc = ContractSortService.comparator("closedAt", false);
        List<ContractSortRow> one = ru.rvip.parallelsort.ParallelMergeSort.sort(rows, asc, 1).sorted();
        List<ContractSortRow> eight = ru.rvip.parallelsort.ParallelMergeSort.sort(rows, asc, 8).sorted();
        assertEquals(ids(one), ids(eight));
        assertEquals(List.of(2L, 3L, 1L, 4L), ids(one));
        assertTrue(one.get(2).closedAt() == null && one.get(3).closedAt() == null);

        Comparator<ContractSortRow> byOpened = ContractSortService.comparator("openedAt", false);
        List<Long> opened = ids(ru.rvip.parallelsort.ParallelMergeSort.sort(rows, byOpened, 4).sorted());
        assertEquals(List.of(2L, 4L, 3L, 1L), opened);

        Comparator<ContractSortRow> desc = ContractSortService.comparator("id", true);
        assertEquals(List.of(4L, 3L, 2L, 1L), ids(ru.rvip.parallelsort.ParallelMergeSort.sort(rows, desc, 2).sorted()));
    }

    @Test
    void innHasValidChecksum() {
        String inn = ContractSortService.inn(42);
        assertEquals(10, inn.length());
        int[] weights = {2, 4, 10, 3, 5, 9, 4, 6, 8};
        int sum = 0;
        for (int i = 0; i < 9; i++) {
            sum += weights[i] * (inn.charAt(i) - '0');
        }
        assertEquals((sum % 11) % 10, inn.charAt(9) - '0');
    }

    private static List<Long> ids(List<ContractSortRow> rows) {
        List<Long> ids = new ArrayList<>();
        for (ContractSortRow row : rows) {
            ids.add(row.id());
        }
        return ids;
    }

    private static ContractSortRow row(Long id, LocalDate opened, LocalDate closed) {
        return new ContractSortRow(id, "N-" + id, "Org", "7707083893", "Manager", "ACTIVE", opened, closed);
    }
}
