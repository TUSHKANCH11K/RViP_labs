package ru.rvip.observability;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

@AutoConfiguration
public class ObservabilityAutoConfiguration {

    @Bean
    public UserMdcFilter userMdcFilter() {
        return new UserMdcFilter();
    }
}
