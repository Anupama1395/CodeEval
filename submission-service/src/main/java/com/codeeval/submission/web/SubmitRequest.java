package com.codeeval.submission.web;

/** Body of POST /api/evaluations. Validation is done by the URL rule chain, not by annotations. */
public record SubmitRequest(String repositoryUrl) {
}
