package com.codeeval.submission.validation;

public class LengthRule extends UrlRule {

    static final int MAX_LENGTH = 300;

    @Override
    protected boolean check(ValidationContext context) {
        if (context.input().length() > MAX_LENGTH) {
            context.reject("The URL is too long (maximum " + MAX_LENGTH + " characters)");
            return false;
        }
        return true;
    }
}
