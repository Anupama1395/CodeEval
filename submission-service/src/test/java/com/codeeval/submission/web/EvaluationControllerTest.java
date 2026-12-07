package com.codeeval.submission.web;

import com.codeeval.submission.application.BrokerUnavailableException;
import com.codeeval.submission.application.EvaluationFacade;
import com.codeeval.submission.application.EvaluationNotFoundException;
import com.codeeval.submission.application.EvaluationView;
import com.codeeval.submission.validation.InvalidRepositoryUrlException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The REST contract: status codes, Location header and problem details. */
@WebMvcTest(EvaluationController.class)
class EvaluationControllerTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    EvaluationFacade facade;

    private static EvaluationView view(String id, String status) {
        return new EvaluationView(id, "acme/app", "https://github.com/acme/app", status, null, null, null, null, null, null,
                null, null, null, null, Instant.now(), null, null, List.of(), List.of());
    }

    private static final String BODY = "{\"repositoryUrl\":\"https://github.com/acme/app\"}";

    @Test
    void newSubmissionReturns202WithLocation() throws Exception {
        given(facade.submit(anyString())).willReturn(new EvaluationFacade.SubmitResult(view("e1", "QUEUED"), true));

        mvc.perform(post("/api/evaluations").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isAccepted())
                .andExpect(header().string("Location", "http://localhost/api/evaluations/e1"))
                .andExpect(jsonPath("$.status").value("QUEUED"));
    }

    @Test
    void repeatSubmissionReturns200WithTheRunningEvaluation() throws Exception {
        given(facade.submit(anyString())).willReturn(new EvaluationFacade.SubmitResult(view("e1", "ANALYZING"), false));

        mvc.perform(post("/api/evaluations").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("e1"));
    }

    @Test
    void invalidUrlReturns400ProblemDetailWithAllErrors() throws Exception {
        given(facade.submit(anyString())).willThrow(new InvalidRepositoryUrlException(List.of("bad owner", "bad repo")));

        mvc.perform(post("/api/evaluations").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid repository URL"))
                .andExpect(jsonPath("$.errors.length()").value(2));
    }

    @Test
    void insightsRouteIsNotMistakenForAnEvaluationId() throws Exception {
        given(facade.insights()).willReturn(com.codeeval.submission.application.InsightsCalculator.calculate(List.of()));

        mvc.perform(get("/api/evaluations/insights"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.repositories").value(0))
                .andExpect(jsonPath("$.grades.A").value(0));
    }

    @Test
    void activityAndTraceRoutesAreNotMistakenForEvaluationIds() throws Exception {
        given(facade.activity(50, null)).willReturn(new com.codeeval.submission.application.PipelineActivity.Summary(
                java.util.Map.of("REQUESTED", 1L), List.of()));
        given(facade.trace("e1")).willReturn(List.of());
        given(facade.trace("nope")).willThrow(new EvaluationNotFoundException("nope"));

        mvc.perform(get("/api/evaluations/activity")).andExpect(status().isOk()).andExpect(jsonPath("$.counts.REQUESTED").value(1));
        mvc.perform(get("/api/evaluations/e1/trace")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/evaluations/nope/trace")).andExpect(status().isNotFound());
    }

    @Test
    void unknownIdReturns404() throws Exception {
        given(facade.get("nope")).willThrow(new EvaluationNotFoundException("nope"));

        mvc.perform(get("/api/evaluations/nope")).andExpect(status().isNotFound());
    }

    @Test
    void brokerOutageReturns503() throws Exception {
        given(facade.submit(anyString())).willThrow(new BrokerUnavailableException("down", null));

        mvc.perform(post("/api/evaluations").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isServiceUnavailable());
    }
}
