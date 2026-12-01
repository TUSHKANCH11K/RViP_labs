package ru.rvip.parallelsort;

import java.util.List;

/**
 * Результат параллельной сортировки слиянием.
 *
 * @param sorted           новый список, исходный не меняется
 * @param requestedThreads запрошенное число потоков
 * @param effectiveThreads фактическое число потоков пула
 * @param durationNanos    время от разбиения до итогового списка
 * @param rounds           шаги алгоритма; пусто, если trace=false
 */
public record SortResult<T>(
        List<T> sorted,
        int requestedThreads,
        int effectiveThreads,
        long durationNanos,
        List<RoundInfo> rounds
) {
}
