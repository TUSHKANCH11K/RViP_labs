package ru.rvip.gateway.auth;

public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Неверные учетные данные");
    }
}