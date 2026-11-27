package ru.rvip.report.exception;

public class FileServiceUnavailableException extends RuntimeException {

    public FileServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
