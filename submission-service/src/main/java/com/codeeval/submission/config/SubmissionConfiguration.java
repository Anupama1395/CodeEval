package com.codeeval.submission.config;

import com.codeeval.events.messaging.CodeEvalMessagingConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@Import(CodeEvalMessagingConfiguration.class)
public class SubmissionConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }
}
