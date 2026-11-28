package ru.rvip.contract.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;
import ru.rvip.contract.config.FileServiceProperties;
import ru.rvip.contract.dto.stored.StoredFileInfo;
import ru.rvip.contract.exception.StorageUnavailableException;
import ru.rvip.contract.exception.StoredReportNotFoundException;

import java.net.URI;
import java.time.Duration;
import java.util.List;

@Slf4j
@Component
public class FileStorageClient {

    private final RestTemplate restTemplate;
    private final String baseUrl;

    public FileStorageClient(FileServiceProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(3));
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        this.restTemplate = new RestTemplate(requestFactory);
        this.baseUrl = trimSlash(properties.url());
    }

    public List<StoredFileInfo> listFiles() {
        log.info("listFiles thread={}", Thread.currentThread().getName());
        try {
            ResponseEntity<List<StoredFileInfo>> response = restTemplate.exchange(
                    baseUrl + "/api/files",
                    HttpMethod.GET,
                    null,
                    new ParameterizedTypeReference<>() {
                    }
            );
            return response.getBody() == null ? List.of() : response.getBody();
        } catch (HttpStatusCodeException exception) {
            throw mapStatus(exception, null);
        } catch (ResourceAccessException exception) {
            throw new StorageUnavailableException("Файловое хранилище недоступно", exception);
        }
    }

    public byte[] downloadFile(String fileName) {
        log.info("downloadFile thread={} fileName={}", Thread.currentThread().getName(), fileName);
        URI uri = UriComponentsBuilder
                .fromUriString(baseUrl)
                .path("/api/files/{fileName}")
                .buildAndExpand(fileName)
                .encode()
                .toUri();
        try {
            ResponseEntity<byte[]> response = restTemplate.exchange(uri, HttpMethod.GET, null, byte[].class);
            if (response.getBody() == null) {
                throw new StorageUnavailableException("Пустой ответ file-service для файла " + fileName);
            }
            return response.getBody();
        } catch (HttpStatusCodeException exception) {
            throw mapStatus(exception, fileName);
        } catch (ResourceAccessException exception) {
            throw new StorageUnavailableException("Файловое хранилище недоступно", exception);
        }
    }

    private RuntimeException mapStatus(HttpStatusCodeException exception, String fileName) {
        if (exception.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
            String name = fileName == null ? "файл" : fileName;
            return new StoredReportNotFoundException("Отчет «" + name + "» не найден в хранилище");
        }
        return new StorageUnavailableException(
                "file-service ответил " + exception.getStatusCode().value(), exception);
    }

    private static String trimSlash(String url) {
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("file-service.url не задан");
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
