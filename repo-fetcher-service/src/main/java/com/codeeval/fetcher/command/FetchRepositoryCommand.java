package com.codeeval.fetcher.command;

import com.codeeval.events.RepositorySnapshot;
import com.codeeval.fetcher.source.RepositoryCoordinates;
import com.codeeval.fetcher.source.RepositorySource;

/** Concrete command: fetch one repository from a source (the receiver). */
public final class FetchRepositoryCommand implements Command<RepositorySnapshot> {

    private final RepositorySource source;
    private final RepositoryCoordinates repository;

    public FetchRepositoryCommand(RepositorySource source, RepositoryCoordinates repository) {
        this.source = source;
        this.repository = repository;
    }

    @Override
    public RepositorySnapshot execute() {
        return source.fetch(repository);
    }

    @Override
    public String description() {
        return "fetch " + repository.fullName();
    }
}
