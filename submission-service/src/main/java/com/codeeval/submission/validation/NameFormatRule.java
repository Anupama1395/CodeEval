package com.codeeval.submission.validation;

import java.util.regex.Pattern;

/** GitHub's own naming rules, so obviously invalid names never reach the GitHub API. */
public class NameFormatRule extends UrlRule {

    private static final Pattern OWNER = Pattern.compile("^[A-Za-z0-9](?:[A-Za-z0-9]|-(?=[A-Za-z0-9])){0,38}$");
    private static final Pattern REPOSITORY = Pattern.compile("^[A-Za-z0-9._-]{1,100}$");

    @Override
    protected boolean check(ValidationContext context) {
        if (!OWNER.matcher(context.owner()).matches()) {
            context.reject("'" + context.owner() + "' is not a valid GitHub user or organization name");
        }
        String repo = context.repository();
        if (!REPOSITORY.matcher(repo).matches() || repo.equals(".") || repo.equals("..")) {
            context.reject("'" + repo + "' is not a valid GitHub repository name");
        }
        return true;
    }
}
