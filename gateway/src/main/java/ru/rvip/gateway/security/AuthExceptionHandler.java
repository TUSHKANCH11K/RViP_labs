package ru.rvip.gateway.security;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import ru.rvip.common.error.ErrorResponse;
import ru.rvip.gateway.auth.InvalidCredentialsException;
import ru.rvip.gateway.metrics.AuthMetrics;

import java.time.OffsetDateTime;

@RestControllerAdvice
public class AuthExceptionHandler {

    private final AuthMetrics authMetrics;

    public AuthExceptionHandler(AuthMetrics authMetrics) {
        this.authMetrics = authMetrics;
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public Mono<ResponseEntity<ErrorResponse>> handleInvalidCredentials(InvalidCredentialsException exception,
                                                                          ServerWebExchange exchange) {
        authMetrics.recordLoginFailure();
        ErrorResponse body = new ErrorResponse(
                OffsetDateTime.now(),
                HttpStatus.UNAUTHORIZED.value(),
                HttpStatus.UNAUTHORIZED.getReasonPhrase(),
                exception.getMessage(),
                exchange.getRequest().getPath().value(),
                null
        );
        return Mono.just(ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(body));
    }
}