package com.codeeval.analyzer.config;

import com.codeeval.analyzer.suite.AnalyzerSuites;
import com.codeeval.events.messaging.CodeEvalMessagingConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@Import(CodeEvalMessagingConfiguration.class)
public class AnalyzerConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    AnalyzerSuites analyzerSuites(Clock clock) {
        return new AnalyzerSuites(clock);
    }
}
