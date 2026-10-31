package com.smartfootball.notification;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(NotificationController.class)
class NotificationControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean NotificationService service;
    @MockitoBean JwtDecoder decoder;

    @Test
    void rejectsAnonymousAccess() throws Exception {
        mvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsInvalidCreateRequestBeforeCallingService() throws Exception {
        mvc.perform(post("/api/v1/notifications").with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"recipientSubject":"","title":"","message":""}
                        """))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsUnboundedPagination() throws Exception {
        mvc.perform(get("/api/v1/notifications").with(jwt())

                .param("size", "101"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsNegativePage() throws Exception {
        mvc.perform(get("/api/v1/notifications").with(jwt())

                .param("page", "-1"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
