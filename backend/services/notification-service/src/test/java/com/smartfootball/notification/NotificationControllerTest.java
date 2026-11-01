package com.smartfootball.notification;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.List;

@WebMvcTest(NotificationController.class)
@Import(NotificationService.class)
class NotificationControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean NotificationRepository repository;
    @MockitoBean JwtDecoder decoder;

    @Test
    void rejectsAnonymousAccess() throws Exception {
        mvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsInvalidCreateRequestBeforeCallingService() throws Exception {
        mvc.perform(post("/api/v1/notifications").with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"recipientSubject":"","title":"","message":""}
                        """))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsUnboundedPagination() throws Exception {
        mvc.perform(get("/api/v1/notifications").with(jwt())

                .param("size", "101"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsNegativePage() throws Exception {
        mvc.perform(get("/api/v1/notifications").with(jwt())

                .param("page", "-1"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsExcessiveOffsetBeforeCallingRepository() throws Exception {
        mvc.perform(get("/api/v1/notifications").with(jwt())
                .param("page", "2147483647").param("size", "100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("The requested page exceeds the supported offset range"));
        verifyNoInteractions(repository);
    }

    @Test
    void collectionUsesSharedContentContract() throws Exception {
        InboxNotification notification = new InboxNotification(new CreateNotificationRequest(
                "reader", "Training update", "Training starts at 10:00."));
        when(repository.findByRecipientSubject(eq("reader"), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(notification), PageRequest.of(0, 20), 1));
        mvc.perform(get("/api/v1/notifications").with(jwt().jwt(token -> token.subject("reader"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].title").value("Training update"))
                .andExpect(jsonPath("$.items").doesNotExist())
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1));
    }
}
