package ru.rvip.contract.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;
import ru.rvip.common.entity.ContractStatus;
import ru.rvip.contract.repository.ContractRepository;

import java.time.Duration;

@Component
public class ContractMetrics {

    private final MeterRegistry registry;
    private final ContractRepository contractRepository;
    private final Counter contractsCreated;
    private final Counter contractsClosed;

    public ContractMetrics(MeterRegistry registry, ContractRepository contractRepository) {
        this.registry = registry;
        this.contractRepository = contractRepository;
        // OpenMetrics резервирует суффикс _created, поэтому имя meters → contracts_creation_total
        // (см. recording rule contracts_created_total в prometheus.yml).
        contractsCreated = Counter.builder("contracts.creation")
                .description("Созданные договоры")
                .register(registry);
        contractsClosed = Counter.builder("contracts.closed")
                .description("Закрытые договоры")
                .register(registry);
    }

    @PostConstruct
    void registerGauges() {
        Gauge.builder("contracts.active", contractRepository,
                        repo -> repo.countByStatus(ContractStatus.ACTIVE))
                .description("Активные договоры")
                .register(registry);
    }

    public void recordContractCreated() {
        contractsCreated.increment();
    }

    public void recordContractClosed() {
        contractsClosed.increment();
    }

    public void recordStoredReportsFetch(String mode, long durationMs) {
        registry.timer("stored.reports.fetch.duration", "mode", mode)
                .record(Duration.ofMillis(durationMs));
    }

    public void recordSort(int threads, long durationNanos) {
        registry.timer("contracts.sort.duration", "threads", Integer.toString(threads))
                .record(Duration.ofNanos(durationNanos));
    }
}