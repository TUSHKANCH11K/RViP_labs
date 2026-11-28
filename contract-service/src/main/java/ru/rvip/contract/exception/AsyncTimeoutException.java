package ru.rvip.contract.exception;

public class AsyncTimeoutException extends RuntimeException {

    public AsyncTimeoutException(String message) {
        super(message);
    }

    public AsyncTimeoutException(String message, Throwable cause) {
        super(message, cause);
    }
}
