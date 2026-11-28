package ru.rvip.report.messaging;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import ru.rvip.common.messaging.ReportFileMessage;
import ru.rvip.common.messaging.ReportsRabbitNames;
import ru.rvip.report.exception.QueueUnavailableException;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReportFilePublisher {

    private final RabbitTemplate rabbitTemplate;

    public void publish(ReportFileMessage message) {
        try {
            CorrelationData correlation = new CorrelationData(message.messageId());
            rabbitTemplate.convertAndSend(
                    ReportsRabbitNames.EXCHANGE,
                    ReportsRabbitNames.ROUTING_KEY,
                    message,
                    amqpMessage -> {
                        amqpMessage.getMessageProperties().setDeliveryMode(
                                org.springframework.amqp.core.MessageDeliveryMode.PERSISTENT);
                        amqpMessage.getMessageProperties().setMessageId(message.messageId());
                        amqpMessage.getMessageProperties().setContentType("application/json");
                        return amqpMessage;
                    },
                    correlation
            );
            log.info("Сообщение отправлено в очередь: messageId={}, fileName={}, rows={}",
                    message.messageId(), message.fileName(), message.rowsCount());
        } catch (AmqpException exception) {
            log.warn("RabbitMQ недоступен при публикации messageId={}: {}", message.messageId(), exception.getMessage());
            throw new QueueUnavailableException("Очередь RabbitMQ недоступна", exception);
        }
    }
}
