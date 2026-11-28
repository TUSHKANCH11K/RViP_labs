package ru.rvip.contract.exception;

public class StoredReportNotFoundException extends RuntimeException {

    public StoredReportNotFoundException(String message) {
        super(message);
    }
}
