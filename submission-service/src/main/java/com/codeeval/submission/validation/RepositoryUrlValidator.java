package com.codeeval.submission.validation;

import org.springframework.stereotype.Component;

/** Builds the standard chain once and runs it for each submission. */
@Component
public class RepositoryUrlValidator {

    private final UrlRule chain;

    public RepositoryUrlValidator() {
        chain = new NotBlankRule();
        chain.then(new LengthRule())
                .then(new GitHubUrlRule())
                .then(new NameFormatRule())
                .then(new ReservedPathRule());
    }

    /** @return the parsed owner and repository; throws if any rule failed */
    public ValidationContext validate(String input) {
        ValidationContext context = new ValidationContext(input);
        chain.validate(context);
        if (!context.isValid()) {
            throw new InvalidRepositoryUrlException(context.errors());
        }
        return context;
    }
}
