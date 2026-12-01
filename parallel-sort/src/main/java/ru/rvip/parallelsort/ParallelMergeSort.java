package ru.rvip.parallelsort;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Параллельная сортировка слиянием.
 * Сначала массив делится на T непрерывных частей, каждая сортируется слиянием в своём потоке.
 * Дальше соседние группы сливаются, пока не останется один список.
 * Потоки создаются через {@link ExecutorService}, готовые параллельные сортировки не используются.
 */
public final class ParallelMergeSort {

    private ParallelMergeSort() {
    }

    public static <T> SortResult<T> sort(List<T> data, Comparator<? super T> comparator, int threads) {
        return sort(data, comparator, threads, false);
    }

    public static <T> SortResult<T> sort(List<T> data,
                                         Comparator<? super T> comparator,
                                         int threads,
                                         boolean trace) {
        if (data == null) {
            throw new IllegalArgumentException("Список не задан");
        }
        if (comparator == null) {
            throw new IllegalArgumentException("Компаратор не задан");
        }
        if (threads <= 0) {
            throw new IllegalArgumentException("Число потоков должно быть положительным");
        }

        int n = data.size();
        if (n <= 1) {
            long started = System.nanoTime();
            List<T> copy = new ArrayList<>(data);
            int effective = n == 0 ? 0 : 1;
            return new SortResult<>(copy, threads, effective, System.nanoTime() - started, List.of());
        }

        int effective = Math.min(threads, n);
        long started = System.nanoTime();
        List<List<T>> groups = split(data, effective);
        ExecutorService pool = Executors.newFixedThreadPool(effective, new NamedThreadFactory());
        List<RoundInfo> rounds = trace ? new ArrayList<>() : null;
        try {
            List<Callable<List<T>>> firstRound = new ArrayList<>(groups.size());
            for (List<T> chunk : groups) {
                firstRound.add(() -> mergeSort(chunk, comparator));
            }
            groups = invoke(pool, firstRound);
            if (rounds != null) {
                rounds.add(new RoundInfo(1, effective, snapshot(groups)));
            }

            int roundNumber = 2;
            while (groups.size() > 1) {
                int workers = (groups.size() + 1) / 2;
                List<Callable<List<T>>> tasks = new ArrayList<>(workers);
                for (int i = 0; i < groups.size(); i += 2) {
                    if (i + 1 < groups.size()) {
                        List<T> left = groups.get(i);
                        List<T> right = groups.get(i + 1);
                        tasks.add(() -> merge(left, right, comparator));
                    } else {
                        List<T> tail = groups.get(i);
                        tasks.add(() -> new ArrayList<>(tail));
                    }
                }
                groups = invoke(pool, tasks);
                if (rounds != null) {
                    rounds.add(new RoundInfo(roundNumber, workers, snapshot(groups)));
                }
                roundNumber++;
            }
            return new SortResult<>(
                    groups.get(0),
                    threads,
                    effective,
                    System.nanoTime() - started,
                    rounds == null ? List.of() : List.copyOf(rounds));
        } finally {
            pool.shutdownNow();
        }
    }

    private static <T> List<List<T>> split(List<T> data, int parts) {
        int n = data.size();
        int base = n / parts;
        int index = 0;
        List<List<T>> chunks = new ArrayList<>(parts);
        for (int i = 0; i < parts; i++) {
            int size = i == parts - 1 ? n - index : base;
            chunks.add(new ArrayList<>(data.subList(index, index + size)));
            index += size;
        }
        return chunks;
    }

    private static <T> List<T> mergeSort(List<T> data, Comparator<? super T> comparator) {
        int n = data.size();
        if (n <= 1) {
            return new ArrayList<>(data);
        }
        int mid = n / 2;
        List<T> left = mergeSort(data.subList(0, mid), comparator);
        List<T> right = mergeSort(data.subList(mid, n), comparator);
        return merge(left, right, comparator);
    }

    private static <T> List<T> merge(List<T> left, List<T> right, Comparator<? super T> comparator) {
        List<T> merged = new ArrayList<>(left.size() + right.size());
        int i = 0;
        int j = 0;
        while (i < left.size() && j < right.size()) {
            if (comparator.compare(left.get(i), right.get(j)) <= 0) {
                merged.add(left.get(i++));
            } else {
                merged.add(right.get(j++));
            }
        }
        while (i < left.size()) {
            merged.add(left.get(i++));
        }
        while (j < right.size()) {
            merged.add(right.get(j++));
        }
        return merged;
    }

    private static <T> List<List<T>> invoke(ExecutorService pool, List<Callable<List<T>>> tasks) {
        try {
            List<Future<List<T>>> futures = pool.invokeAll(tasks);
            List<List<T>> result = new ArrayList<>(futures.size());
            for (Future<List<T>> future : futures) {
                result.add(future.get());
            }
            return result;
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Сортировка прервана", exception);
        } catch (ExecutionException exception) {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException("Ошибка сортировки", cause);
        }
    }

    private static <T> List<List<T>> snapshot(List<List<T>> groups) {
        List<List<T>> copy = new ArrayList<>(groups.size());
        for (List<T> group : groups) {
            copy.add(List.copyOf(group));
        }
        return List.copyOf(copy);
    }

    private static final class NamedThreadFactory implements java.util.concurrent.ThreadFactory {
        private final AtomicInteger sequence = new AtomicInteger();

        @Override
        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "psort-" + sequence.getAndIncrement());
            thread.setDaemon(true);
            return thread;
        }
    }
}
