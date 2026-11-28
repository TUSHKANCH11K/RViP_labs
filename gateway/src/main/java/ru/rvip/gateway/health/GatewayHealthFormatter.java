package ru.rvip.gateway.health;

import ru.rvip.gateway.dto.GatewayHealthResponse;

import java.util.ArrayList;
import java.util.List;

public final class GatewayHealthFormatter {

    private GatewayHealthFormatter() {
    }

    public static String downMessage(boolean contractUp, boolean reportUp, boolean fileUp, boolean rabbitUp) {
        List<String> down = new ArrayList<>();
        if (!contractUp) {
            down.add("contract-service");
        }
        if (!reportUp) {
            down.add("report-service");
        }
        if (!fileUp) {
            down.add("file-service");
        }
        if (!rabbitUp) {
            down.add("rabbitmq");
        }
        if (down.isEmpty()) {
            return null;
        }
        return "Недоступен: " + String.join(", ", down);
    }

    public static GatewayHealthResponse response(boolean contractUp,
                                                 boolean reportUp,
                                                 boolean fileUp,
                                                 boolean rabbitUp) {
        boolean allUp = contractUp && reportUp && fileUp && rabbitUp;
        return new GatewayHealthResponse(
                allUp ? "UP" : "DOWN",
                "UP",
                new GatewayHealthResponse.ServiceHealth(contractUp ? "UP" : "DOWN"),
                new GatewayHealthResponse.ServiceHealth(reportUp ? "UP" : "DOWN"),
                new GatewayHealthResponse.ServiceHealth(fileUp ? "UP" : "DOWN"),
                new GatewayHealthResponse.ServiceHealth(rabbitUp ? "UP" : "DOWN"),
                downMessage(contractUp, reportUp, fileUp, rabbitUp)
        );
    }
}
