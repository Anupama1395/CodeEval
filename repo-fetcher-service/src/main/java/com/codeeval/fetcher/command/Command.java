package com.codeeval.fetcher.command;

/** Command: a request packaged as an object, so it can be executed, retried and logged uniformly. */
public interface Command<T> {

    T execute();

    String description();
}
