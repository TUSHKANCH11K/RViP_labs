package ru.rvip.common.messaging;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ReportFileMessage(
        String messageId,
        String fileName,
        String contentType,
        String content,
        int rowsCount,
        String createdAt
) {
}
