package ru.rvip.gateway.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

@Component
public class AuthMetrics {

    private final Counter loginSuccess;
    private final Counter loginFailure;
    private final Counter rejectedUnauthorized;
    private final Counter rejectedForbidden;

    public AuthMetrics(MeterRegistry registry) {
        loginSuccess = Counter.builder("auth.login")
                .tag("result", "success")
                .description("Успешные входы")
                .register(registry);
        loginFailure = Counter.builder("auth.login")
                .tag("result", "failure")
                .description("Неудачные входы")
                .register(registry);
        rejectedUnauthorized = Counter.builder("auth.rejected")
                .tag("reason", "unauthorized")
                .description("Отклонено без авторизации")
                .register(registry);
        rejectedForbidden = Counter.builder("auth.rejected")
                .tag("reason", "forbidden")
                .description("Отклонено из-за недостатка прав")
                .register(registry);
    }

    public void recordLoginSuccess() {
        loginSuccess.increment();
    }

    public void recordLoginFailure() {
        loginFailure.increment();
    }

    public void recordUnauthorized() {
        rejectedUnauthorized.increment();
    }

    public void recordForbidden() {
        rejectedForbidden.increment();
    }
}