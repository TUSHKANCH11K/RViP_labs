package ru.rvip.gateway.auth;

import java.util.List;

public record AuthUser(String username, String passwordHash, List<String> roles) {
}