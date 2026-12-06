package com.codeeval.submission.validation;

/**
 * Chain of Responsibility: one rule about the submitted repository URL. Each rule checks the
 * context and either passes it on or stops the chain (when later rules would make no sense,
 * e.g. checking the name format of a URL that could not be parsed).
 */
public abstract class UrlRule {

    private UrlRule next;

    /** Links the next rule and returns it, so a chain reads a.then(b).then(c). */
    public UrlRule then(UrlRule next) {
        this.next = next;
        return next;
    }

    public final void validate(ValidationContext context) {
        boolean continueChain = check(context);
        if (continueChain && next != null) {
            next.validate(context);
        }
    }

    /** @return true to pass the context to the next rule, false to stop here */
    protected abstract boolean check(ValidationContext context);
}
