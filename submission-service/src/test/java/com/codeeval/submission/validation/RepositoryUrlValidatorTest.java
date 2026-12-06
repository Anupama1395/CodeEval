package com.codeeval.submission.validation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RepositoryUrlValidatorTest {

    private final RepositoryUrlValidator validator = new RepositoryUrlValidator();

    @ParameterizedTest
    @ValueSource(strings = {
            "https://github.com/spring-projects/spring-petclinic",
            "http://www.github.com/spring-projects/spring-petclinic/",
            "https://github.com/spring-projects/spring-petclinic.git",
            "https://github.com/spring-projects/spring-petclinic/tree/main/src",
            "github.com/spring-projects/spring-petclinic",
            "git@github.com:spring-projects/spring-petclinic.git",
            "  spring-projects/spring-petclinic  "})
    void acceptsTheCommonWaysOfWritingARepository(String input) {
        ValidationContext result = validator.validate(input);

        assertThat(result.owner()).isEqualTo("spring-projects");
        assertThat(result.repository()).isEqualTo("spring-petclinic");
    }

    @Test
    void blankInputStopsTheChainWithOneMessage() {
        assertThatThrownBy(() -> validator.validate("   "))
                .isInstanceOfSatisfying(InvalidRepositoryUrlException.class,
                        e -> assertThat(e.errors()).singleElement().asString().contains("Enter a GitHub repository URL"));
    }

    @Test
    void otherHostsAreRejected() {
        assertThatThrownBy(() -> validator.validate("https://gitlab.com/group/project"))
                .hasMessageContaining("Only repositories on github.com");
    }

    @Test
    void ownerAndRepositoryAreBothRequired() {
        assertThatThrownBy(() -> validator.validate("https://github.com/spring-projects"))
                .hasMessageContaining("both the owner and the repository");
    }

    @Test
    void nameRulesReportEveryProblem() {
        assertThatThrownBy(() -> validator.validate("https://github.com/-bad-/bad repo"))
                .isInstanceOfSatisfying(InvalidRepositoryUrlException.class, e -> assertThat(e.errors()).hasSizeGreaterThanOrEqualTo(1));
        assertThatThrownBy(() -> validator.validate("-bad-/re$po"))
                .isInstanceOfSatisfying(InvalidRepositoryUrlException.class, e -> assertThat(e.errors()).hasSize(2));
    }

    @Test
    void gitHubPagesAreNotRepositories() {
        assertThatThrownBy(() -> validator.validate("https://github.com/orgs/spring-projects"))
                .hasMessageContaining("GitHub page");
    }

    @Test
    void overlyLongInputIsRejectedBeforeParsing() {
        assertThatThrownBy(() -> validator.validate("a/" + "b".repeat(400))).hasMessageContaining("too long");
    }
}
