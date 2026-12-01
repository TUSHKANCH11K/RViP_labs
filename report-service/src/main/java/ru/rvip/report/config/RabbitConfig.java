package ru.rvip.report.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import ru.rvip.common.messaging.ReportsRabbitTopology;

@Configuration
@Import(ReportsRabbitTopology.class)
public class RabbitConfig {

    private static final Logger log = LoggerFactory.getLogger(RabbitConfig.class);

    @Bean
    public MessageConverter jacksonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         MessageConverter jacksonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jacksonMessageConverter);
        template.setMandatory(true);
        // ObservationRegistry берётся из ApplicationContext (см. RabbitTemplate.obtainObservationRegistry).
        template.setObservationEnabled(true);
        template.setConfirmCallback((correlation, ack, cause) -> {
            if (ack) {
                log.info("RabbitMQ confirm OK correlation={}", correlation != null ? correlation.getId() : null);
            } else {
                log.warn("RabbitMQ confirm NACK correlation={} cause={}",
                        correlation != null ? correlation.getId() : null, cause);
            }
        });
        template.setReturnsCallback(returned -> log.warn(
                "RabbitMQ return exchange={} routingKey={} replyCode={} replyText={} messageId={}",
                returned.getExchange(),
                returned.getRoutingKey(),
                returned.getReplyCode(),
                returned.getReplyText(),
                returned.getMessage().getMessageProperties().getMessageId()
        ));
        return template;
    }
}
