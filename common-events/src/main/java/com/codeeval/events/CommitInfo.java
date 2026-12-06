package com.codeeval.events;

import java.time.Instant;

public record CommitInfo(String sha, String author, Instant date, String message) {
}
