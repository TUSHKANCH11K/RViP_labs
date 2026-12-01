package ru.rvip.gateway.filter;

import io.micrometer.context.ContextSnapshot;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class AccessLogGlobalFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(AccessLogGlobalFilter.class);

    private final Tracer tracer;

    public AccessLogGlobalFilter(ObjectProvider<Tracer> tracerProvider) {
        this.tracer = tracerProvider.getIfAvailable();
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long started = System.nanoTime();
        return ReactiveSecurityContextHolder.getContext()
                .map(ctx -> ctx.getAuthentication() != null && ctx.getAuthentication().isAuthenticated()
                        ? ctx.getAuthentication().getName()
                        : "anonymous")
                .defaultIfEmpty("anonymous")
                .flatMap(username -> chain.filter(exchange)
                        .doOnEach(signal -> {
                            if (!signal.isOnComplete() && !signal.isOnError()) {
                                return;
                            }
                            String traceId = "-";
                            if (tracer != null && signal.getContextView() != null) {
                                try (ContextSnapshot.Scope ignored =
                                             ContextSnapshot.setAllThreadLocalsFrom(signal.getContextView())) {
                                    Span span = tracer.currentSpan();
                                    if (span != null) {
                                        traceId = span.context().traceId();
                                    }
                                }
                            }
                            ServerHttpRequest request = exchange.getRequest();
                            Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
                            String target = route == null ? "gateway" : route.getId();
                            int status = exchange.getResponse().getStatusCode() == null
                                    ? 0
                                    : exchange.getResponse().getStatusCode().value();
                            long millis = (System.nanoTime() - started) / 1_000_000;
                            String query = request.getURI().getRawQuery();
                            String path = query == null
                                    ? request.getURI().getRawPath()
                                    : request.getURI().getRawPath() + "?" + query;
                            log.info("traceId={} {} {} user={} -> {} status={} {}ms",
                                    traceId, request.getMethod(), path, username, target, status, millis);
                        }));
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
