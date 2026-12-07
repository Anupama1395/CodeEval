package com.codeeval.notification.web;

import com.codeeval.notification.application.InvalidSubscriptionException;
import com.codeeval.notification.application.SubscriptionNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

/** Turns expected errors into RFC 9457 problem details. */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(InvalidSubscriptionException.class)
    ProblemDetail invalid(InvalidSubscriptionException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
        problem.setTitle("Invalid subscription");
        problem.setProperty("errors", e.errors());
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadable(HttpMessageNotReadableException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST,
                "The request body is not valid JSON or has an unknown format/notifyOn value");
        problem.setTitle("Invalid subscription");
        problem.setProperty("errors", List.of(problem.getDetail()));
        return problem;
    }

    @ExceptionHandler(SubscriptionNotFoundException.class)
    ProblemDetail notFound(SubscriptionNotFoundException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
        problem.setTitle("Subscription not found");
        return problem;
    }
}
