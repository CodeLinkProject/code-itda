package com.codeitda.learning;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class LearningClockConfiguration {
    @Bean
    Clock learningClock() {
        return Clock.systemUTC();
    }
}
