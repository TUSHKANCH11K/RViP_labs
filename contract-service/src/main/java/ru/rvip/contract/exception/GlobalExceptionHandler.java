package ru.rvip.contract.exception;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import ru.rvip.common.entity.ContractStatus;
import ru.rvip.common.error.ErrorResponse;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(ResourceNotFoundException exception, HttpServletRequest request) {
        log.warn("Ресурс не найден: {}", exception.getMessage());
        return response(HttpStatus.NOT_FOUND, exception.getMessage(), request, null);
    }

    @ExceptionHandler(StoredReportNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleStoredReportNotFound(StoredReportNotFoundException exception,
                                                                     HttpServletRequest request) {
        log.warn("Сохранённый отчет не найден: {}", exception.getMessage());
        return response(HttpStatus.NOT_FOUND, exception.getMessage(), request, null);
    }

    @ExceptionHandler(StorageUnavailableException.class)
    public ResponseEntity<ErrorResponse> handleStorageUnavailable(StorageUnavailableException exception,
                                                                   HttpServletRequest request) {
        log.warn("Файловое хранилище недоступно: {}", exception.getMessage());
        return response(HttpStatus.SERVICE_UNAVAILABLE, "Файловое хранилище недоступно", request, null);
    }

    @ExceptionHandler(AsyncTimeoutException.class)
    public ResponseEntity<ErrorResponse> handleAsyncTimeout(AsyncTimeoutException exception,
                                                             HttpServletRequest request) {
        log.warn("Таймаут асинхронной операции: {}", exception.getMessage());
        return response(HttpStatus.GATEWAY_TIMEOUT, exception.getMessage(), request, null);
    }

    @ExceptionHandler(InvalidBatchRequestException.class)
    public ResponseEntity<ErrorResponse> handleInvalidBatch(InvalidBatchRequestException exception,
                                                             HttpServletRequest request) {
        log.warn("Некорректный batch-запрос: {}", exception.getMessage());
        return response(HttpStatus.BAD_REQUEST, exception.getMessage(), request, null);
    }

    @ExceptionHandler({CompletionException.class, ExecutionException.class})
    public ResponseEntity<ErrorResponse> handleCompletion(Exception exception, HttpServletRequest request) {
        Throwable cause = unwrap(exception);
        if (cause instanceof StoredReportNotFoundException notFound) {
            return handleStoredReportNotFound(notFound, request);
        }
        if (cause instanceof StorageUnavailableException unavailable) {
            return handleStorageUnavailable(unavailable, request);
        }
        if (cause instanceof AsyncTimeoutException timeout) {
            return handleAsyncTimeout(timeout, request);
        }
        if (cause instanceof InvalidBatchRequestException invalid) {
            return handleInvalidBatch(invalid, request);
        }
        if (cause instanceof TimeoutException) {
            return handleAsyncTimeout(new AsyncTimeoutException("Превышено время ожидания ответа файлового хранилища", cause), request);
        }
        log.error("Необработанная асинхронная ошибка", cause);
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "Внутренняя ошибка сервера", request, null);
    }

    @ExceptionHandler(ConflictException.class)
    public ResponseEntity<ErrorResponse> handleConflict(ConflictException exception, HttpServletRequest request) {
        log.warn("Конфликт состояния: {}", exception.getMessage());
        return response(HttpStatus.CONFLICT, exception.getMessage(), request, null);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException exception,
                                                              HttpServletRequest request) {
        log.warn("Нарушение целостности данных", exception);
        String message = isDuplicateContractNumber(exception)
                ? "Договор с таким номером уже существует"
                : "Нарушено ограничение целостности данных";
        return response(HttpStatus.CONFLICT, message, request, null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException exception,
                                                           HttpServletRequest request) {
        Map<String, String> fields = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(fieldError -> {
            String fieldMessage = fieldError.getDefaultMessage() == null
                    ? "Некорректное значение"
                    : fieldError.getDefaultMessage();
            fields.merge(fieldError.getField(), fieldMessage, (left, right) -> left + "; " + right);
        });
        log.warn("Ошибка валидации {}: {}", request.getRequestURI(), fields);
        return response(HttpStatus.BAD_REQUEST, "Ошибка валидации входных данных", request, fields);
    }

    @ExceptionHandler(InvalidSortException.class)
    public ResponseEntity<ErrorResponse> handleInvalidSort(InvalidSortException exception, HttpServletRequest request) {
        log.warn("Некорректные параметры сортировки: {}", exception.getMessage());
        return response(HttpStatus.BAD_REQUEST, exception.getMessage(), request, null);
    }

    @ExceptionHandler(InvalidSearchException.class)
    public ResponseEntity<ErrorResponse> handleInvalidSearch(InvalidSearchException exception, HttpServletRequest request) {
        log.warn("Ошибка поиска {}: {}", request.getRequestURI(), exception.getFields());
        return response(HttpStatus.BAD_REQUEST, exception.getMessage(), request, exception.getFields());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErrorResponse> handleTypeMismatch(MethodArgumentTypeMismatchException exception,
                                                             HttpServletRequest request) {
        String message;
        if (exception.getRequiredType() == ContractStatus.class) {
            message = "Статус должен быть ACTIVE или CLOSED";
        } else if (exception.getRequiredType() == LocalDate.class) {
            message = "Дата " + exception.getName() + " должна быть в формате YYYY-MM-DD";
        } else {
            message = "Некорректное значение параметра " + exception.getName();
        }
        log.warn("Некорректный параметр {}: {}", exception.getName(), exception.getValue());
        return response(HttpStatus.BAD_REQUEST, message, request, null);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleUnreadable(HttpMessageNotReadableException exception,
                                                           HttpServletRequest request) {
        log.warn("Некорректное тело запроса {}", request.getRequestURI());
        return response(HttpStatus.BAD_REQUEST, "Некорректное тело запроса", request, null);
    }

    private ResponseEntity<ErrorResponse> response(HttpStatus status,
                                                    String message,
                                                    HttpServletRequest request,
                                                    Map<String, String> fields) {
        ErrorResponse body = new ErrorResponse(
                OffsetDateTime.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI(),
                fields == null || fields.isEmpty() ? null : fields
        );
        return ResponseEntity.status(status).body(body);
    }

    private boolean isDuplicateContractNumber(Throwable exception) {
        Throwable current = exception;
        while (current != null) {
            String text = current.getMessage();
            if (text != null && (text.contains("contract_number") || text.contains("23505"))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static Throwable unwrap(Throwable exception) {
        Throwable current = exception;
        while ((current instanceof CompletionException || current instanceof ExecutionException)
                && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }
}
