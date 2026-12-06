package com.codeeval.fetcher.source;

import com.codeeval.events.RepositorySnapshot;
import com.codeeval.fetcher.github.GitHubClient;
import com.codeeval.fetcher.github.GitHubProperties;
import com.codeeval.fetcher.github.GitHubUnavailableException;
import com.codeeval.fetcher.github.RepositoryNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Checks the adapter's translation of GitHub's JSON and error codes, against a fake GitHub. */
class GitHubRepositoryAdapterTest {

    private static final String API = "https://api.github.test";
    private MockRestServiceServer github;
    private GitHubRepositoryAdapter adapter;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(API);
        github = MockRestServiceServer.bindTo(builder).build();
        adapter = new GitHubRepositoryAdapter(new GitHubClient(builder.build()), GitHubProperties.defaults(API));
    }

    private void json(String path, String body) {
        github.expect(requestTo(API + path)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    }

    @Test
    void combinesFiveGitHubResponsesIntoOneSnapshot() {
        json("/repos/acme/shop", """
                {"name":"shop","full_name":"acme/shop","owner":{"login":"acme"},"description":"A shop",
                 "html_url":"https://github.com/acme/shop","default_branch":"main","language":"Java",
                 "stargazers_count":42,"forks_count":3,"open_issues_count":1,"license":{"spdx_id":"MIT"},
                 "topics":["spring"],"archived":false,"created_at":"2024-01-01T00:00:00Z","pushed_at":"2026-11-30T12:00:00Z"}""");
        json("/repos/acme/shop/git/trees/main?recursive=1", """
                {"truncated":false,"tree":[{"path":"README.md","type":"blob"},{"path":"src","type":"tree"},
                 {"path":"src/test/java/ShopTest.java","type":"blob"}]}""");
        github.expect(requestTo(API + "/repos/acme/shop/readme"))
                .andRespond(withSuccess("# Shop\n## Installation", MediaType.TEXT_PLAIN));
        json("/repos/acme/shop/languages", "{\"Java\":9000,\"HTML\":100}");
        json("/repos/acme/shop/commits?per_page=30", """
                [{"sha":"abcdef123456","author":{"login":"ann"},
                  "commit":{"message":"Add cart\\n\\ndetails","author":{"name":"Ann","date":"2026-11-30T12:00:00Z"}}}]""");

        RepositorySnapshot s = adapter.fetch(new RepositoryCoordinates("acme", "shop"));

        github.verify();
        assertThat(s.fullName()).isEqualTo("acme/shop");
        assertThat(s.stars()).isEqualTo(42);
        assertThat(s.license()).isEqualTo("MIT");
        assertThat(s.languages()).containsEntry("Java", 9000L);
        assertThat(s.paths()).containsExactlyInAnyOrder("README.md", "src/", "src/test/java/ShopTest.java");
        assertThat(s.readme()).contains("Installation");
        assertThat(s.pushedAt()).isEqualTo(Instant.parse("2026-11-30T12:00:00Z"));
        assertThat(s.recentCommits()).singleElement().satisfies(c -> {
            assertThat(c.sha()).isEqualTo("abcdef1");
            assertThat(c.author()).isEqualTo("ann");
            assertThat(c.message()).isEqualTo("Add cart");
        });
    }

    @Test
    void largeTreesKeepRootFilesWhenTruncated() {
        RestClient.Builder builder = RestClient.builder().baseUrl(API);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        GitHubProperties twoPaths = new GitHubProperties(API, null, null, 2, 0, 0, null, 0, 0, null);
        GitHubRepositoryAdapter small = new GitHubRepositoryAdapter(new GitHubClient(builder.build()), twoPaths);
        server.expect(requestTo(API + "/repos/acme/big")).andRespond(withSuccess(
                "{\"name\":\"big\",\"full_name\":\"acme/big\",\"default_branch\":\"main\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(API + "/repos/acme/big/git/trees/main?recursive=1")).andRespond(withSuccess("""
                {"truncated":false,"tree":[{"path":"a/deep/File.java","type":"blob"},{"path":"b/x.txt","type":"blob"},
                 {"path":"gradlew","type":"blob"},{"path":"LICENSE","type":"blob"}]}""", MediaType.APPLICATION_JSON));
        server.expect(requestTo(API + "/repos/acme/big/readme")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        server.expect(requestTo(API + "/repos/acme/big/languages")).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(API + "/repos/acme/big/commits?per_page=30")).andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        RepositorySnapshot s = small.fetch(new RepositoryCoordinates("acme", "big"));

        assertThat(s.paths()).containsExactly("gradlew", "LICENSE");
        assertThat(s.treeTruncated()).isTrue();
    }

    @Test
    void aMissingRepositoryIsAPermanentError() {
        github.expect(requestTo(API + "/repos/acme/nope")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThatThrownBy(() -> adapter.fetch(new RepositoryCoordinates("acme", "nope")))
                .isInstanceOf(RepositoryNotFoundException.class)
                .hasMessageContaining("acme/nope");
    }

    @Test
    void aRateLimitIsATemporaryError() {
        github.expect(requestTo(API + "/repos/acme/shop")).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> adapter.fetch(new RepositoryCoordinates("acme", "shop")))
                .isInstanceOfSatisfying(GitHubUnavailableException.class, e -> assertThat(e.isRateLimited()).isTrue());
    }

    @Test
    void anEmptyRepositoryWithoutReadmeStillProducesASnapshot() {
        json("/repos/acme/empty", "{\"name\":\"empty\",\"full_name\":\"acme/empty\",\"default_branch\":\"main\"}");
        github.expect(requestTo(API + "/repos/acme/empty/git/trees/main?recursive=1")).andRespond(withStatus(HttpStatus.CONFLICT));
        github.expect(requestTo(API + "/repos/acme/empty/readme")).andRespond(withStatus(HttpStatus.NOT_FOUND));
        json("/repos/acme/empty/languages", "{}");
        github.expect(requestTo(API + "/repos/acme/empty/commits?per_page=30")).andRespond(withStatus(HttpStatus.CONFLICT));

        RepositorySnapshot s = adapter.fetch(new RepositoryCoordinates("acme", "empty"));

        assertThat(s.paths()).isEmpty();
        assertThat(s.readme()).isEmpty();
        assertThat(s.recentCommits()).isEmpty();
        assertThat(s.primaryLanguage()).isNull();
    }
}
