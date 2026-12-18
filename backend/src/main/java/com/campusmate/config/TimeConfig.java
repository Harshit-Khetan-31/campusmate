package com.campusmate.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** One injectable {@link Clock} in college time, so "today" is testable and never depends on the server's zone. */
@Configuration
public class TimeConfig {

    @Bean
    Clock clock(AppProperties props) {
        return Clock.system(ZoneId.of(props.zone()));
    }
}
