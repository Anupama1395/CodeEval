package com.codeeval.fetcher.github;

/** GitHub answered 404: the repository does not exist or is private. Retrying will not help. */
public class RepositoryNotFoundException extends RuntimeException {
    public RepositoryNotFoundException(String fullName) {
        super("Repository " + fullName + " was not found on GitHub (it may be private or misspelled)");
    }
}
