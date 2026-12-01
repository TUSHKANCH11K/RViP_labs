package ru.rvip.file.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class FileMetrics {

    private final Counter filesStored;
    private final Counter filesStoreFailed;

    public FileMetrics(MeterRegistry registry) {
        filesStored = Counter.builder("files.stored")
                .description("Успешно сохранённые файлы из очереди")
                .register(registry);
        filesStoreFailed = Counter.builder("files.store.failed")
                .description("Ошибки сохранения файлов из очереди")
                .register(registry);
    }

    public void recordStored() {
        filesStored.increment();
    }

    public void recordStoreFailed() {
        filesStoreFailed.increment();
    }
}