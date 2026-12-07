package com.codeeval.notification.web;

import com.codeeval.notification.application.InvalidSubscriptionException;
import com.codeeval.notification.application.SubscriptionNotFoundException;
import com.codeeval.notification.application.SubscriptionService;
import com.codeeval.notification.domain.NotifyOn;
import com.codeeval.notification.persistence.NotificationRecordRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static com.codeeval.notification.support.Samples.subscription;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The REST contract of the notification service. */
@WebMvcTest(NotificationController.class)
class NotificationControllerTest {

    @Autowired
    MockMvc mvc;
    @MockitoBean
    SubscriptionService subscriptions;
    @MockitoBean
    NotificationRecordRepository history;

    @Test
    void subscribingReturns201WithLocation() throws Exception {
        given(subscriptions.create(any())).willReturn(subscription("acme/*", NotifyOn.FAILURES, "https://hooks/x"));

        mvc.perform(post("/api/subscriptions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetUrl\":\"https://hooks/x\",\"repositoryFilter\":\"acme/*\",\"notifyOn\":\"FAILURES\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.notifyOn").value("FAILURES"));
    }

    @Test
    void invalidSubscriptionReturns400WithAllErrors() throws Exception {
        given(subscriptions.create(any())).willThrow(new InvalidSubscriptionException(List.of("a", "b")));

        mvc.perform(post("/api/subscriptions").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid subscription"))
                .andExpect(jsonPath("$.errors.length()").value(2));
    }

    @Test
    void unknownFormatValueReturns400() throws Exception {
        mvc.perform(post("/api/subscriptions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetUrl\":\"https://hooks/x\",\"format\":\"TEAMS\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deletingReturns204Or404() throws Exception {
        mvc.perform(delete("/api/subscriptions/1")).andExpect(status().isNoContent());

        willThrow(new SubscriptionNotFoundException(2L)).given(subscriptions).delete(2L);
        mvc.perform(delete("/api/subscriptions/2")).andExpect(status().isNotFound());
    }
}
