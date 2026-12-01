package ru.rvip.parallelsort;

import java.util.List;

/**
 * Один раунд параллельного слияния.
 *
 * @param round   номер раунда, с 1
 * @param threads сколько потоков работало в раунде
 * @param groups  группы после раунда
 */
public record RoundInfo(int round, int threads, List<? extends List<?>> groups) {
}
