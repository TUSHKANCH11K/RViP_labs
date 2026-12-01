package ru.rvip.gateway.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import ru.rvip.gateway.config.AuthUsersProperties;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class AuthUserService {

    private static final Logger log = LoggerFactory.getLogger(AuthUserService.class);

    private final Map<String, AuthUser> usersByName;
    private final PasswordEncoder passwordEncoder;

    public AuthUserService(AuthUsersProperties authUsersProperties, PasswordEncoder passwordEncoder) {
        this.passwordEncoder = passwordEncoder;
        this.usersByName = authUsersProperties.getUsers().stream()
                .map(entry -> new AuthUser(entry.getUsername(), entry.getPasswordHash(), List.copyOf(entry.getRoles())))
                .collect(Collectors.toMap(AuthUser::username, user -> user));
    }

    public AuthUser authenticate(String username, String password) {
        AuthUser user = usersByName.get(username);
        if (user == null || !passwordEncoder.matches(password, user.passwordHash())) {
            log.warn("Неудачная попытка входа для пользователя {}", username);
            throw new InvalidCredentialsException();
        }
        return user;
    }

    public AuthUser findByUsername(String username) {
        return usersByName.get(username);
    }
}