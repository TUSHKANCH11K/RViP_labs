package ru.rvip.gateway.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "app")
public class ReportServiceInstancesProperties {

    private String contractServiceUrl = "http://localhost:8081";
    private List<String> reportServiceUrls = new ArrayList<>(List.of(
            "http://localhost:8082",
            "http://localhost:8083"
    ));

    public String getContractServiceUrl() {
        return contractServiceUrl;
    }

    public void setContractServiceUrl(String contractServiceUrl) {
        this.contractServiceUrl = contractServiceUrl;
    }

    public List<String> getReportServiceUrls() {
        return reportServiceUrls;
    }

    public void setReportServiceUrls(List<String> reportServiceUrls) {
        this.reportServiceUrls = reportServiceUrls;
    }
}
