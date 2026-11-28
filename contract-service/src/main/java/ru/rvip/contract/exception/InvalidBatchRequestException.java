package ru.rvip.contract.exception;

public class InvalidBatchRequestException extends RuntimeException {

    public InvalidBatchRequestException(String message) {
        super(message);
    }
}
