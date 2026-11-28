package ru.rvip.file.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import ru.rvip.common.messaging.ReportFileMessage;
import ru.rvip.common.messaging.ReportsRabbitNames;
import ru.rvip.file.exception.InvalidFileException;
import ru.rvip.file.service.FileStorageService;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReportFileListener {

    private final FileStorageService fileStorageService;

    @RabbitListener(queues = ReportsRabbitNames.QUEUE)
    public void onMessage(ReportFileMessage message) {
        if (message == null
                || message.fileName() == null || message.fileName().isBlank()
                || message.content() == null || message.content().isBlank()) {
            log.warn("Невалидное сообщение отчета отклонено без повторов: {}", message);
            throw new AmqpRejectAndDontRequeueException("Невалидное сообщение ReportFileMessage");
        }
        try {
            boolean stored = fileStorageService.storeFromQueue(
                    message.messageId(),
                    message.fileName(),
                    message.contentType(),
                    message.content()
            );
            log.info("Сообщение обработано: messageId={}, fileName={}, stored={}",
                    message.messageId(), message.fileName(), stored);
        } catch (InvalidFileException exception) {
            log.warn("Невалидное сообщение messageId={}, fileName={}: {}",
                    message.messageId(), message.fileName(), exception.getMessage());
            throw new AmqpRejectAndDontRequeueException(exception.getMessage(), exception);
        } catch (RuntimeException exception) {
            log.error("Ошибка обработки messageId={}, fileName={}: {}",
                    message.messageId(), message.fileName(), exception.getMessage(), exception);
            throw exception;
        }
    }
}
