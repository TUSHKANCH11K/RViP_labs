package ru.rvip.file.service;

import io.minio.GetObjectArgs;
import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.Result;
import io.minio.StatObjectArgs;
import io.minio.errors.ErrorResponseException;
import io.minio.messages.Item;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ru.rvip.file.config.MinioProperties;
import ru.rvip.file.dto.FileInfoResponse;
import ru.rvip.file.dto.FileUploadResponse;
import ru.rvip.file.exception.FileNotFoundException;
import ru.rvip.file.exception.InvalidFileException;
import ru.rvip.file.exception.StorageUnavailableException;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class FileStorageService {

    private static final DateTimeFormatter SUFFIX = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final MinioClient minioClient;
    private final MinioProperties properties;

    public FileUploadResponse upload(MultipartFile file) {
        validate(file);
        String originalName = sanitizeFileName(file.getOriginalFilename());
        String objectName = uniqueName(originalName);
        String contentType = resolveContentType(file.getContentType());
        try (InputStream inputStream = file.getInputStream()) {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectName)
                    .stream(inputStream, file.getSize(), -1)
                    .contentType(contentType)
                    .build());
            OffsetDateTime uploadedAt = OffsetDateTime.now(ZoneOffset.UTC);
            log.info("Файл сохранен в MinIO: name={}, size={}", objectName, file.getSize());
            return new FileUploadResponse(objectName, file.getSize(), contentType, uploadedAt);
        } catch (InvalidFileException | FileNotFoundException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new StorageUnavailableException("Не удалось сохранить файл в MinIO", exception);
        }
    }

    public List<FileInfoResponse> list() {
        try {
            List<FileInfoResponse> files = new ArrayList<>();
            Iterable<Result<Item>> results = minioClient.listObjects(ListObjectsArgs.builder()
                    .bucket(properties.bucket())
                    .recursive(true)
                    .build());
            for (Result<Item> result : results) {
                Item item = result.get();
                if (item.isDir()) {
                    continue;
                }
                Instant modified = item.lastModified() == null ? Instant.EPOCH : item.lastModified().toInstant();
                files.add(new FileInfoResponse(
                        item.objectName(),
                        item.size(),
                        OffsetDateTime.ofInstant(modified, ZoneOffset.UTC)
                ));
            }
            files.sort(Comparator.comparing(FileInfoResponse::lastModified).reversed());
            log.info("Список файлов MinIO: count={}", files.size());
            return files;
        } catch (Exception exception) {
            throw new StorageUnavailableException("Не удалось получить список файлов из MinIO", exception);
        }
    }

    public DownloadedFile download(String fileName) {
        String objectName = sanitizeFileName(fileName);
        try {
            var stat = minioClient.statObject(StatObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectName)
                    .build());
            InputStream stream = minioClient.getObject(GetObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectName)
                    .build());
            String contentType = stat.contentType() == null || stat.contentType().isBlank()
                    ? MediaType.APPLICATION_OCTET_STREAM_VALUE
                    : stat.contentType();
            log.info("Скачивание файла из MinIO: name={}, size={}", objectName, stat.size());
            return new DownloadedFile(objectName, contentType, stat.size(), new InputStreamResource(stream));
        } catch (ErrorResponseException exception) {
            if (exception.errorResponse() != null && "NoSuchKey".equals(exception.errorResponse().code())) {
                throw new FileNotFoundException("Файл " + objectName + " не найден");
            }
            throw new StorageUnavailableException("Не удалось скачать файл из MinIO", exception);
        } catch (FileNotFoundException | InvalidFileException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new StorageUnavailableException("Не удалось скачать файл из MinIO", exception);
        }
    }

    /**
     * Сохраняет CSV из сообщения очереди. Идемпотентно по имени объекта / messageId в метаданных.
     *
     * @return true если объект записан, false если пропущен как дубликат
     */
    public boolean storeFromQueue(String messageId, String fileName, String contentType, String content) {
        String objectName = sanitizeFileName(fileName);
        if (content == null || content.isBlank()) {
            throw new InvalidFileException("Содержимое файла пустое");
        }
        if (!objectName.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new InvalidFileException("Разрешены только файлы .csv");
        }
        try {
            if (objectExists(objectName)) {
                var stat = minioClient.statObject(StatObjectArgs.builder()
                        .bucket(properties.bucket())
                        .object(objectName)
                        .build());
                String existingMessageId = stat.userMetadata() == null ? null : stat.userMetadata().get("messageid");
                if (existingMessageId == null || messageId.equals(existingMessageId) || messageId.equalsIgnoreCase(existingMessageId)) {
                    log.info("Пропуск дубликата messageId={}, fileName={}", messageId, objectName);
                    return false;
                }
            }
            byte[] bytes = content.getBytes(StandardCharsets.UTF_8);
            String resolvedType = resolveContentType(contentType);
            try (InputStream inputStream = new ByteArrayInputStream(bytes)) {
                minioClient.putObject(PutObjectArgs.builder()
                        .bucket(properties.bucket())
                        .object(objectName)
                        .stream(inputStream, bytes.length, -1)
                        .contentType(resolvedType)
                        .userMetadata(Map.of("messageid", messageId == null ? "" : messageId))
                        .build());
            }
            log.info("Файл из очереди сохранен в MinIO: messageId={}, name={}, size={}", messageId, objectName, bytes.length);
            return true;
        } catch (InvalidFileException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new StorageUnavailableException("Не удалось сохранить файл из очереди в MinIO", exception);
        }
    }

    public boolean objectExists(String fileName) {
        String objectName = sanitizeFileName(fileName);
        try {
            minioClient.statObject(StatObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectName)
                    .build());
            return true;
        } catch (ErrorResponseException exception) {
            if (exception.errorResponse() != null && "NoSuchKey".equals(exception.errorResponse().code())) {
                return false;
            }
            throw new StorageUnavailableException("Не удалось проверить файл в MinIO", exception);
        } catch (InvalidFileException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new StorageUnavailableException("Не удалось проверить файл в MinIO", exception);
        }
    }

    public void delete(String fileName) {
        String objectName = sanitizeFileName(fileName);
        try {
            minioClient.statObject(StatObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectName)
                    .build());
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(objectName)
                    .build());
            log.info("Файл удален из MinIO: {}", objectName);
        } catch (ErrorResponseException exception) {
            if (exception.errorResponse() != null && "NoSuchKey".equals(exception.errorResponse().code())) {
                throw new FileNotFoundException("Файл " + objectName + " не найден");
            }
            throw new StorageUnavailableException("Не удалось удалить файл из MinIO", exception);
        } catch (FileNotFoundException | InvalidFileException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new StorageUnavailableException("Не удалось удалить файл из MinIO", exception);
        }
    }

    private void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InvalidFileException("Файл не должен быть пустым");
        }
        String name = file.getOriginalFilename();
        if (name == null || name.isBlank()) {
            throw new InvalidFileException("Имя файла обязательно");
        }
        String sanitized = sanitizeFileName(name);
        if (!sanitized.toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new InvalidFileException("Разрешены только файлы .csv");
        }
    }

    private String sanitizeFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            throw new InvalidFileException("Имя файла обязательно");
        }
        String trimmed = fileName.trim();
        if (trimmed.contains("/") || trimmed.contains("\\") || trimmed.contains("..")) {
            throw new InvalidFileException("Некорректное имя файла");
        }
        return trimmed;
    }

    private String uniqueName(String originalName) {
        try {
            minioClient.statObject(StatObjectArgs.builder()
                    .bucket(properties.bucket())
                    .object(originalName)
                    .build());
            int dot = originalName.lastIndexOf('.');
            String base = dot > 0 ? originalName.substring(0, dot) : originalName;
            String ext = dot > 0 ? originalName.substring(dot) : "";
            return base + "-" + SUFFIX.format(OffsetDateTime.now(ZoneOffset.UTC)) + ext;
        } catch (ErrorResponseException exception) {
            if (exception.errorResponse() != null && "NoSuchKey".equals(exception.errorResponse().code())) {
                return originalName;
            }
            throw new StorageUnavailableException("Не удалось проверить имя файла в MinIO", exception);
        } catch (Exception exception) {
            throw new StorageUnavailableException("Не удалось проверить имя файла в MinIO", exception);
        }
    }

    private String resolveContentType(String contentType) {
        if (contentType == null || contentType.isBlank() || MediaType.APPLICATION_OCTET_STREAM_VALUE.equals(contentType)) {
            return "text/csv";
        }
        return contentType;
    }

    public record DownloadedFile(String fileName, String contentType, long size, InputStreamResource resource) {
    }
}
