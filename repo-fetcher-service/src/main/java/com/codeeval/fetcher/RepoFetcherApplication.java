package com.codeeval.fetcher;

import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * Repo fetcher service: the only service that talks to the GitHub API. It turns an
 * EvaluationRequested event into a RepositoryFetched event (or EvaluationFailed).
 */
@SpringBootApplication
public class RepoFetcherApplication {

    /** Reads fetcher.properties, so the services can share one classpath in the acceptance tests. */
    public static final String CONFIG_NAME = "fetcher";

    public static void main(String[] args) {
        new SpringApplicationBuilder(RepoFetcherApplication.class)
                .properties("spring.config.name=" + CONFIG_NAME)
                .run(args);
    }
}
