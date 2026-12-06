package com.codeeval.submission.validation;

public class NotBlankRule extends UrlRule {
    @Override
    protected boolean check(ValidationContext context) {
        if (context.input().isEmpty()) {
            context.reject("Enter a GitHub repository URL, for example https://github.com/spring-projects/spring-petclinic");
            return false;
        }
        return true;
    }
}
