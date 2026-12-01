package ru.rvip.gateway.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureWebTestClient
@TestPropertySource(properties = {
        "app.jwt.secret=abcdefghijklmnopqrstuvwxyz012345",
        "JWT_SECRET=abcdefghijklmnopqrstuvwxyz012345",
        "management.zipkin.tracing.endpoint=http://localhost:9411/api/v2/spans"
})
class AuthSecurityTest {

    @Autowired
    private WebTestClient webTestClient;

    @Value("${app.jwt.secret}")
    private String jwtSecret;

    @Test
    void loginSuccess() {
        webTestClient.post()
                .uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"username\":\"admin\",\"password\":\"admin123\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.accessToken").isNotEmpty()
                .jsonPath("$.tokenType").isEqualTo("Bearer")
                .jsonPath("$.expiresIn").isNumber();
    }

    @Test
    void loginFailReturns401() {
        webTestClient.post()
                .uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"username\":\"admin\",\"password\":\"wrong\"}")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.message").isEqualTo("Неверные учетные данные");
    }

    @Test
    void noTokenReturns401OnContracts() {
        webTestClient.get()
                .uri("/api/contracts")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void garbageTokenReturns401() {
        webTestClient.get()
                .uri("/api/contracts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not.a.valid.jwt")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void expiredTokenReturns401() throws Exception {
        Instant past = Instant.now().minus(10, ChronoUnit.MINUTES);
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer("rvip-gateway")
                .subject("user")
                .issueTime(Date.from(past.minus(5, ChronoUnit.MINUTES)))
                .expirationTime(Date.from(past))
                .claim("roles", List.of("USER"))
                .build();
        SignedJWT signedJwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        signedJwt.sign(new MACSigner(jwtSecret.getBytes(StandardCharsets.UTF_8)));

        webTestClient.get()
                .uri("/api/contracts")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + signedJwt.serialize())
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void userDeleteReturns403() {
        String token = loginToken("user", "user123");
        webTestClient.delete()
                .uri("/api/contracts/1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void adminDeleteIsNotRejectedBySecurity() {
        String token = loginToken("admin", "admin123");
        webTestClient.delete()
                .uri("/api/contracts/1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().value(status -> {
                    if (status == 401 || status == 403) {
                        throw new AssertionError("Ожидался пропуск DELETE для ADMIN, получен " + status);
                    }
                });
    }

    @Test
    void spoofUserHeaderIgnoredOnMe() {
        String token = loginToken("user", "user123");
        webTestClient.get()
                .uri("/api/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-User-Name", "admin")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.username").isEqualTo("user")
                .jsonPath("$.name").isEqualTo("Виктория Кудяева");
    }

    @Test
    void seedWithoutTokenIsUnauthorized() {
        webTestClient.post()
                .uri("/api/contracts/seed?count=1")
                .exchange()
                .expectStatus().isUnauthorized();
    }

    @Test
    void userCannotSeed() {
        String token = loginToken("user", "user123");
        webTestClient.post()
                .uri("/api/contracts/seed?count=1")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .exchange()
                .expectStatus().isForbidden();
    }

    @Test
    void actuatorPrometheusReturns404() {
        webTestClient.get()
                .uri("/actuator/prometheus")
                .exchange()
                .expectStatus().isNotFound();
    }

    private String loginToken(String username, String password) {
        return webTestClient.post()
                .uri("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}")
                .exchange()
                .expectStatus().isOk()
                .expectBody(TokenResponse.class)
                .returnResult()
                .getResponseBody()
                .accessToken();
    }
}