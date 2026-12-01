package ru.rvip.parallelsort;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParallelMergeSortTest {

    @Test
    void assignmentExample() {
        List<Integer> input = List.of(3, 2, 6, 9, 2, 3, 5, 8, 2, 1, 11);
        SortResult<Integer> result = ParallelMergeSort.sort(input, Comparator.naturalOrder(), 5, true);

        assertEquals(List.of(1, 2, 2, 2, 3, 3, 5, 6, 8, 9, 11), result.sorted());
        assertEquals(5, result.requestedThreads());
        assertEquals(5, result.effectiveThreads());
        assertEquals(4, result.rounds().size());
        assertEquals(List.of(5, 3, 2, 1), result.rounds().stream().map(RoundInfo::threads).toList());
        assertEquals(List.of(
                List.of(2, 3),
                List.of(6, 9),
                List.of(2, 3),
                List.of(5, 8),
                List.of(1, 2, 11)
        ), result.rounds().get(0).groups());
        assertEquals(List.of(
                List.of(2, 3, 6, 9),
                List.of(2, 3, 5, 8),
                List.of(1, 2, 11)
        ), result.rounds().get(1).groups());
        assertEquals(List.of(
                List.of(2, 2, 3, 3, 5, 6, 8, 9),
                List.of(1, 2, 11)
        ), result.rounds().get(2).groups());
        assertEquals(List.of(List.of(1, 2, 2, 2, 3, 3, 5, 6, 8, 9, 11)), result.rounds().get(3).groups());
        assertEquals(input, List.of(3, 2, 6, 9, 2, 3, 5, 8, 2, 1, 11));
        assertTrue(result.durationNanos() >= 0);
    }

    @Test
    void matchesCollectionsSort() {
        int[] threads = {1, 2, 3, 5, 8, 64};
        int[] sizes = {0, 1, 2, 10, 1000, 100_000};
        for (int n : sizes) {
            List<Integer> data = randomList(n);
            List<Integer> expected = new ArrayList<>(data);
            Collections.sort(expected);
            for (int threadCount : threads) {
                SortResult<Integer> result = ParallelMergeSort.sort(data, Comparator.naturalOrder(), threadCount);
                assertEquals(expected, result.sorted(), "n=" + n + " threads=" + threadCount);
                assertTrue(result.rounds().isEmpty());
            }
        }
    }

    @Test
    void stableForEqualKeys() {
        record Item(int key, int id) {
        }
        List<Item> data = List.of(
                new Item(2, 1),
                new Item(1, 2),
                new Item(2, 3),
                new Item(1, 4),
                new Item(2, 5),
                new Item(3, 6),
                new Item(1, 7)
        );
        List<Item> sorted = ParallelMergeSort.sort(data, Comparator.comparingInt(Item::key), 4).sorted();
        assertEquals(List.of(2, 4, 7, 1, 3, 5, 6), sorted.stream().map(Item::id).toList());
    }

    @Test
    void edgeValues() {
        List<Integer> negatives = List.of(0, -2, -2, 4, -1);
        assertEquals(List.of(-2, -2, -1, 0, 4),
                ParallelMergeSort.sort(negatives, Comparator.naturalOrder(), 3).sorted());

        List<Integer> duplicates = List.of(5, 5, 5, 1, 1);
        assertEquals(List.of(1, 1, 5, 5, 5),
                ParallelMergeSort.sort(duplicates, Comparator.naturalOrder(), 8).sorted());

        SortResult<Integer> wider = ParallelMergeSort.sort(List.of(3, 1), Comparator.naturalOrder(), 10);
        assertEquals(2, wider.effectiveThreads());
        assertEquals(List.of(1, 3), wider.sorted());

        SortResult<Integer> singleThread = ParallelMergeSort.sort(List.of(4, 1, 4), Comparator.naturalOrder(), 1);
        assertEquals(1, singleThread.effectiveThreads());
        assertEquals(List.of(1, 4, 4), singleThread.sorted());

        List<Integer> withNulls = new ArrayList<>();
        withNulls.add(2);
        withNulls.add(null);
        withNulls.add(1);
        withNulls.add(null);
        assertEquals(java.util.Arrays.asList(1, 2, null, null),
                ParallelMergeSort.sort(withNulls, Comparator.nullsLast(Comparator.naturalOrder()), 2).sorted());
    }

    @Test
    void rejectsBadArguments() {
        assertThrows(IllegalArgumentException.class,
                () -> ParallelMergeSort.sort(null, Comparator.naturalOrder(), 2));
        assertThrows(IllegalArgumentException.class,
                () -> ParallelMergeSort.sort(List.of(1), null, 2));
        assertThrows(IllegalArgumentException.class,
                () -> ParallelMergeSort.sort(List.of(1), Comparator.naturalOrder(), 0));
        assertThrows(IllegalArgumentException.class,
                () -> ParallelMergeSort.sort(List.of(1), Comparator.naturalOrder(), -3));
    }

    @Test
    void concurrentCallsDoNotInterfere() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CyclicBarrier barrier = new CyclicBarrier(8);
        try {
            List<List<Integer>> inputs = new ArrayList<>();
            List<Future<List<Integer>>> futures = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                List<Integer> data = randomList(2_000 + i);
                inputs.add(data);
                futures.add(pool.submit(() -> {
                    barrier.await();
                    return ParallelMergeSort.sort(data, Comparator.naturalOrder(), 4).sorted();
                }));
            }
            for (int i = 0; i < futures.size(); i++) {
                List<Integer> expected = new ArrayList<>(inputs.get(i));
                Collections.sort(expected);
                assertEquals(expected, futures.get(i).get());
            }
        } finally {
            pool.shutdownNow();
        }
    }

    private static List<Integer> randomList(int n) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<Integer> data = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            data.add(random.nextInt(-1_000, 1_000));
        }
        return data;
    }
}
