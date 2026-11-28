package ru.rvip.common.messaging;

public final class ReportsRabbitNames {

    public static final String EXCHANGE = "reports.exchange";
    public static final String ROUTING_KEY = "reports.file";
    public static final String QUEUE = "reports.file.queue";

    public static final String DLX = "reports.dlx";
    public static final String DLQ = "reports.file.dlq";
    public static final String DLQ_ROUTING_KEY = "reports.file.dlq";

    private ReportsRabbitNames() {
    }
}
