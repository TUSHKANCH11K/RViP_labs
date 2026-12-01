package ru.rvip.gateway.auth;

import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;
import ru.rvip.gateway.metrics.AuthMetrics;

@RestController
public class AuthController {

    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final AuthUserService authUserService;
    private final JwtTokenService jwtTokenService;
    private final AuthMetrics authMetrics;

    public AuthController(AuthUserService authUserService,
                          JwtTokenService jwtTokenService,
                          AuthMetrics authMetrics) {
        this.authUserService = authUserService;
        this.jwtTokenService = jwtTokenService;
        this.authMetrics = authMetrics;
    }

    @PostMapping("/api/auth/login")
    public Mono<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthUser user = authUserService.authenticate(request.username(), request.password());
        authMetrics.recordLoginSuccess();
        log.info("Успешный вход пользователя {}", user.username());
        return Mono.just(jwtTokenService.createToken(user));
    }

    @GetMapping("/api/auth/me")
    public Mono<MeResponse> me(@AuthenticationPrincipal Jwt jwt) {
        MeResponse me = jwtTokenService.meFromJwt(jwt);
        log.info("Токен разобран: username={} name={}", me.username(), me.name());
        return Mono.just(me);
    }
}