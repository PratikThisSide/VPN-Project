package com.openmesh.vpn.infrastructure.config;

import com.openmesh.vpn.domain.common.TimeSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
public class TimeConfig {

    @Bean
    TimeSource timeSource() {
        return TimeSource.system();
    }
}