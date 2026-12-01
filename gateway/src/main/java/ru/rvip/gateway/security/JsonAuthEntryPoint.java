package ru.rvip.gateway.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import ru.rvip.common.error.ErrorResponse;
import ru.rvip.gateway.metrics.AuthMetrics;

import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;

@Component
public class JsonAuthEntryPoint implements ServerAuthenticationEntryPoint {

    private final ObjectMapper objectMapper;
    private final AuthMetrics authMetrics;

    public JsonAuthEntryPoint(ObjectMapper objectMapper, AuthMetrics authMetrics) {
        this.objectMapper = objectMapper;
        this.authMetrics = authMetrics;
    }

    @Override
    public Mono<Void> commence(ServerWebExchange exchange, AuthenticationException ex) {
        authMetrics.recordUnauthorized();
        if (exchange.getResponse().isCommitted()) {
            return Mono.empty();
        }
        ErrorResponse body = new ErrorResponse(
                OffsetDateTime.now(),
                HttpStatus.UNAUTHORIZED.value(),
                HttpStatus.UNAUTHORIZED.getReasonPhrase(),
                "Требуется аутентификация",
                exchange.getRequest().getPath().value(),
                null
        );
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(body);
        } catch (Exception encodingError) {
            return Mono.error(encodingError);
        }
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders().setContentType(new MediaType("application", "json", StandardCharsets.UTF_8));
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }
}