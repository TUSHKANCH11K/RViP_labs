package ru.rvip.report.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import ru.rvip.report.config.FileServiceProperties;
import ru.rvip.report.exception.FileServiceUnavailableException;

@Slf4j
@Component
public class FileServiceClient {

    private final RestTemplate restTemplate;
    private final String baseUrl;

    public FileServiceClient(RestTemplate fileRestTemplate, FileServiceProperties properties) {
        this.restTemplate = fileRestTemplate;
        String url = properties.url();
        this.baseUrl = url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    public FileUploadResult upload(String fileName, byte[] csv) {
        String url = baseUrl + "/api/files";
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        ByteArrayResource resource = new ByteArrayResource(csv) {
            @Override
            public String getFilename() {
                return fileName;
            }
        };
        HttpHeaders fileHeaders = new HttpHeaders();
        fileHeaders.setContentType(MediaType.parseMediaType("text/csv"));
        body.add("file", new HttpEntity<>(resource, fileHeaders));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        HttpEntity<MultiValueMap<String, Object>> request = new HttpEntity<>(body, headers);

        long started = System.nanoTime();
        try {
            ResponseEntity<FileUploadResult> response = restTemplate.postForEntity(url, request, FileUploadResult.class);
            log.info("POST {} file={} status={} {}ms", url, fileName, response.getStatusCode().value(), millis(started));
            return response.getBody();
        } catch (HttpStatusCodeException exception) {
            log.info("POST {} file={} status={} {}ms", url, fileName, exception.getStatusCode().value(), millis(started));
            throw exception;
        } catch (ResourceAccessException exception) {
            log.warn("POST {} file={} недоступен {}ms", url, fileName, millis(started));
            throw new FileServiceUnavailableException("Сервис файлов недоступен", exception);
        }
    }

    private long millis(long started) {
        return (System.nanoTime() - started) / 1_000_000;
    }
}
