package com.codeeval.submission.validation;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/**
 * Parses the owner and repository. Accepts https://github.com/owner/repo (with or without
 * www, .git, a trailing path such as /tree/main), github.com/owner/repo, git@github.com:owner/repo.git
 * and the short form owner/repo.
 */
public class GitHubUrlRule extends UrlRule {

    @Override
    protected boolean check(ValidationContext context) {
        String input = context.input();
        String path;
        if (input.startsWith("git@github.com:")) {
            path = input.substring("git@github.com:".length());
        } else if (input.matches("^[^/:\\s]+/[^/:\\s]+$") && !input.toLowerCase(Locale.ROOT).startsWith("github.com/")) {
            path = input;                                    // owner/repo
        } else {
            String withScheme = input.matches("(?i)^https?://.*") ? input : "https://" + input;
            URI uri;
            try {
                uri = new URI(withScheme);
            } catch (URISyntaxException e) {
                context.reject("This is not a valid URL");
                return false;
            }
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            if (!host.equals("github.com") && !host.equals("www.github.com")) {
                context.reject("Only repositories on github.com are supported (got '" + (host.isEmpty() ? input : host) + "')");
                return false;
            }
            path = uri.getPath() == null ? "" : uri.getPath();
        }

        String[] parts = path.replaceAll("^/+", "").split("/");
        if (parts.length < 2 || parts[0].isBlank() || parts[1].isBlank()) {
            context.reject("The URL must include both the owner and the repository name (github.com/owner/repo)");
            return false;
        }
        String repository = parts[1].endsWith(".git") ? parts[1].substring(0, parts[1].length() - 4) : parts[1];
        context.parsed(parts[0], repository);
        return true;
    }
}
