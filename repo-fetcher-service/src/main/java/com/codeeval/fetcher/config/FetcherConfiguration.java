package com.codeeval.fetcher.config;

import com.codeeval.events.messaging.CodeEvalMessagingConfiguration;
import com.codeeval.fetcher.command.RetryingCommandExecutor;
import com.codeeval.fetcher.github.GitHubClient;
import com.codeeval.fetcher.github.GitHubProperties;
import com.codeeval.fetcher.source.CachingRepositorySource;
import com.codeeval.fetcher.source.GitHubRepositoryAdapter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.web.client.RestClient;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(GitHubProperties.class)
@Import(CodeEvalMessagingConfiguration.class)
public class FetcherConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    GitHubClient gitHubClient(RestClient.Builder builder, GitHubProperties props) {
        return new GitHubClient(builder, props);
    }

    /** Callers get the proxy; the adapter behind it is not a bean, so nobody can bypass the cache. */
    @Bean
    CachingRepositorySource repositorySource(GitHubClient client, GitHubProperties props, Clock clock) {
        return new CachingRepositorySource(new GitHubRepositoryAdapter(client, props), props.cacheTtl(),
                props.cacheMaxEntries(), clock);
    }

    @Bean
    RetryingCommandExecutor commandExecutor(GitHubProperties props) {
        return new RetryingCommandExecutor(props.retryAttempts(), props.retryBackoff(), d -> Thread.sleep(d));
    }
}
