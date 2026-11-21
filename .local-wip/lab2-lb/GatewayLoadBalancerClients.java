package ru.rvip.gateway.config;

import org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient;
import org.springframework.context.annotation.Configuration;

@Configuration
@LoadBalancerClient(name = "report-service", configuration = ReportServiceLoadBalancerConfig.class)
public class GatewayLoadBalancerClients {
}
