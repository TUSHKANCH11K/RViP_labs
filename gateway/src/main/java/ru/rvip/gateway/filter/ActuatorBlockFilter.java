package ru.rvip.gateway.filter;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Закрывает /actuator/** на публичном порту шлюза (404).
 * Management-порт (по умолчанию 8088) не блокируется — его скрейпит Prometheus.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ActuatorBlockFilter implements WebFilter {

    private final int managementPort;

    public ActuatorBlockFilter(@Value("${management.server.port:8088}") int managementPort) {
        this.managementPort = managementPort;
    }

    static boolean isBlocked(String path) {
        if (path == null) {
            return false;
        }
        return path.equals("/actuator") || path.startsWith("/actuator/");
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        var local = exchange.getRequest().getLocalAddress();
        if (local != null && local.getPort() == managementPort) {
            return chain.filter(exchange);
        }
        String path = exchange.getRequest().getURI().getRawPath();
        if (isBlocked(path)) {
            return Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND));
        }
        return chain.filter(exchange);
    }
}