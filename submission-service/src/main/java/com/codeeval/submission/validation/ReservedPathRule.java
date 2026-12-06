package com.codeeval.submission.validation;

import java.util.Locale;
import java.util.Set;

/** github.com/orgs/x, github.com/settings/y ... look like owner/repo but are GitHub pages. */
public class ReservedPathRule extends UrlRule {

    private static final Set<String> RESERVED = Set.of("orgs", "settings", "marketplace", "explore", "topics",
            "features", "sponsors", "about", "login", "search", "notifications", "pulls", "issues", "collections", "trending");

    @Override
    protected boolean check(ValidationContext context) {
        if (context.owner() != null && RESERVED.contains(context.owner().toLowerCase(Locale.ROOT))) {
            context.reject("github.com/" + context.owner() + "/... is a GitHub page, not a repository");
        }
        return true;
    }
}
