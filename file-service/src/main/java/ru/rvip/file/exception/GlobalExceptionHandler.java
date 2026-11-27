package ru.rvip.file.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import ru.rvip.common.error.ErrorResponse;

import java.time.OffsetDateTime;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(InvalidFileException.class)
    public ResponseEntity<ErrorResponse> handleInvalid(InvalidFileException exception, HttpServletRequest request) {
        log.warn("Некорректный файл: {}", exception.getMessage());
        return response(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    @ExceptionHandler(FileNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(FileNotFoundException exception, HttpServletRequest request) {
        log.warn("Файл не найден: {}", exception.getMessage());
        return response(HttpStatus.NOT_FOUND, exception.getMessage(), request);
    }

    @ExceptionHandler(StorageUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleUnavailable(StorageUnavailableException exception,
                                                           HttpServletRequest request) {
        log.warn("MinIO недоступен: {}", exception.getMessage());
        return response(HttpStatus.SERVICE_UNAVAILABLE, "Хранилище MinIO недоступно", request);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleTooLarge(MaxUploadSizeExceededException exception,
                                                        HttpServletRequest request) {
        log.warn("Файл слишком большой: {}", exception.getMessage());
        return response(HttpStatus.BAD_REQUEST, "Размер файла не должен превышать 10 МБ", request);
    }

    private ResponseEntity<ErrorResponse> response(HttpStatus status, String message, HttpServletRequest request) {
        ErrorResponse body = new ErrorResponse(
                OffsetDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI(),
                null
        );
        return ResponseEntity.status(status).body(body);
    }
}
