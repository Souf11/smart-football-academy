package com.smartfootball.video;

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

@WebMvcTest(VideoController.class)
class VideoControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean VideoService service;
    @MockitoBean JwtDecoder decoder;

    @Test
    void rejectsAnonymousAccess() throws Exception {
        mvc.perform(get("/api/v1/videos")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsInvalidCreateRequestBeforeCallingService() throws Exception {
        mvc.perform(post("/api/v1/videos").with(jwt())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"teamId":null,"title":"","objectKey":""}
                        """))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsUnboundedPagination() throws Exception {
        mvc.perform(get("/api/v1/videos").with(jwt())
                .param("teamId", "ba108782-32e7-4e12-8fd1-cb9272ce7d2e")
                .param("size", "101"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void rejectsNegativePage() throws Exception {
        mvc.perform(get("/api/v1/videos").with(jwt())
                .param("teamId", "ba108782-32e7-4e12-8fd1-cb9272ce7d2e")
                .param("page", "-1"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }
}
