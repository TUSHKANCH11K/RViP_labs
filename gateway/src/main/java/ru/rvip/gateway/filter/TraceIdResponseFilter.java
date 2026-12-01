package ru.rvip.gateway.filter;

import io.micrometer.context.ContextSnapshot;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Проставляет X-Trace-Id во все ответы (и маршруты Gateway, и контроллеры шлюза).
 * Span берётся из Reactor Context через ContextSnapshot.
 */
@Component
public class TraceIdResponseFilter implements WebFilter, Ordered {

    static final String TRACE_ID_HEADER = "X-Trace-Id";

    private final Tracer tracer;

    public TraceIdResponseFilter(ObjectProvider<Tracer> tracerProvider) {
        this.tracer = tracerProvider.getIfAvailable();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        ServerHttpResponse response = exchange.getResponse();
        response.beforeCommit(() -> Mono.deferContextual(contextView -> {
            if (tracer == null || response.getHeaders().containsKey(TRACE_ID_HEADER)) {
                return Mono.empty();
            }
            try (ContextSnapshot.Scope ignored = ContextSnapshot.setAllThreadLocalsFrom(contextView)) {
                Span span = tracer.currentSpan();
                if (span != null) {
                    response.getHeaders().set(TRACE_ID_HEADER, span.context().traceId());
                }
            }
            return Mono.empty();
        }));
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 5;
    }
}
