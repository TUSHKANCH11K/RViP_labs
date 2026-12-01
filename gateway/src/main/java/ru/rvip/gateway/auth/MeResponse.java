package ru.rvip.gateway.auth;

import java.util.List;

public record MeResponse(String username, List<String> roles, String name) {
}