package com.codeeval.submission.web;

import com.codeeval.submission.application.BrokerUnavailableException;
import com.codeeval.submission.application.EvaluationNotFoundException;
import com.codeeval.submission.validation.InvalidRepositoryUrlException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Turns expected errors into RFC 9457 problem details with a clear message. */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(InvalidRepositoryUrlException.class)
    ProblemDetail invalidUrl(InvalidRepositoryUrlException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
        problem.setTitle("Invalid repository URL");
        problem.setProperty("errors", e.errors());
        return problem;
    }

    @ExceptionHandler(EvaluationNotFoundException.class)
    ProblemDetail notFound(EvaluationNotFoundException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
        problem.setTitle("Evaluation not found");
        return problem;
    }

    @ExceptionHandler(BrokerUnavailableException.class)
    ProblemDetail brokerDown(BrokerUnavailableException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
        problem.setTitle("Message broker unavailable");
        return problem;
    }
}
