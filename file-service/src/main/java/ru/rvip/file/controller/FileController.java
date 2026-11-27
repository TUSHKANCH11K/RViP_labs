package ru.rvip.file.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import ru.rvip.common.error.ErrorResponse;
import ru.rvip.file.dto.FileInfoResponse;
import ru.rvip.file.dto.FileUploadResponse;
import ru.rvip.file.service.FileStorageService;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/files")
@RequiredArgsConstructor
@Tag(name = "Файлы", description = "Загрузка и выдача CSV-отчетов из MinIO")
public class FileController {

    private final FileStorageService fileStorageService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Загрузить CSV-файл")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Файл сохранен"),
            @ApiResponse(responseCode = "400", description = "Некорректный файл",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "MinIO недоступен",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public FileUploadResponse upload(@RequestPart("file") MultipartFile file) {
        return fileStorageService.upload(file);
    }

    @GetMapping
    @Operation(summary = "Список файлов в бакете")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Список файлов"),
            @ApiResponse(responseCode = "503", description = "MinIO недоступен",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public List<FileInfoResponse> list() {
        return fileStorageService.list();
    }

    @GetMapping("/{fileName}")
    @Operation(summary = "Скачать файл")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Файл"),
            @ApiResponse(responseCode = "404", description = "Файл не найден",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "MinIO недоступен",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ResponseEntity<StreamingResponseBody> download(@PathVariable String fileName) {
        FileStorageService.DownloadedFile downloaded = fileStorageService.download(fileName);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(downloaded.fileName(), StandardCharsets.UTF_8)
                .build();
        StreamingResponseBody body = outputStream -> {
            try (InputStream inputStream = downloaded.resource().getInputStream()) {
                inputStream.transferTo(outputStream);
            }
        };
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .contentType(MediaType.parseMediaType(downloaded.contentType()))
                .contentLength(downloaded.size())
                .body(body);
    }

    @DeleteMapping("/{fileName}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Удалить файл")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Файл удален"),
            @ApiResponse(responseCode = "404", description = "Файл не найден",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "503", description = "MinIO недоступен",
                    content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    })
    public void delete(@PathVariable String fileName) {
        fileStorageService.delete(fileName);
    }
}
