package ru.rvip.common.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ReportsRabbitTopology {

    @Bean
    public DirectExchange reportsExchange() {
        return new DirectExchange(ReportsRabbitNames.EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange reportsDlx() {
        return new DirectExchange(ReportsRabbitNames.DLX, true, false);
    }

    @Bean
    public Queue reportsFileQueue() {
        return QueueBuilder.durable(ReportsRabbitNames.QUEUE)
                .withArgument("x-dead-letter-exchange", ReportsRabbitNames.DLX)
                .withArgument("x-dead-letter-routing-key", ReportsRabbitNames.DLQ_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue reportsFileDlq() {
        return QueueBuilder.durable(ReportsRabbitNames.DLQ).build();
    }

    @Bean
    public Binding reportsFileBinding(Queue reportsFileQueue, DirectExchange reportsExchange) {
        return BindingBuilder.bind(reportsFileQueue).to(reportsExchange).with(ReportsRabbitNames.ROUTING_KEY);
    }

    @Bean
    public Binding reportsFileDlqBinding(Queue reportsFileDlq, DirectExchange reportsDlx) {
        return BindingBuilder.bind(reportsFileDlq).to(reportsDlx).with(ReportsRabbitNames.DLQ_ROUTING_KEY);
    }
}
