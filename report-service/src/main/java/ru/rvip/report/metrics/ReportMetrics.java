package ru.rvip.report.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

@Component
public class ReportMetrics {

    private final MeterRegistry registry;
    private final Counter exportQueued;
    private final Counter exportFailed;
    private final Timer exportDuration;

    public ReportMetrics(MeterRegistry registry) {
        this.registry = registry;
        exportQueued = Counter.builder("reports.export")
                .tag("result", "queued")
                .description("Успешно поставленные в очередь экспорты")
                .register(registry);
        exportFailed = Counter.builder("reports.export")
                .tag("result", "failed")
                .description("Неудачные экспорты")
                .register(registry);
        exportDuration = Timer.builder("reports.export.duration")
                .description("Длительность экспорта отчёта")
                .register(registry);
    }

    public Timer.Sample startExport() {
        return Timer.start(registry);
    }

    public void recordExportQueued(Timer.Sample sample) {
        sample.stop(exportDuration);
        exportQueued.increment();
    }

    public void recordExportFailed(Timer.Sample sample) {
        sample.stop(exportDuration);
        exportFailed.increment();
    }
}