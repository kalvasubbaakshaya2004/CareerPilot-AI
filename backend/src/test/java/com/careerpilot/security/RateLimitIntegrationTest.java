package com.careerpilot.security;

import com.careerpilot.jobfinder.JobFinderDtos;
import com.careerpilot.jobfinder.JobFinderService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@TestPropertySource(properties = {
        "careerpilot.rate-limit.enabled=true",
        "careerpilot.rate-limit.login-per-minute=2",
        "careerpilot.rate-limit.register-per-hour=2",
        "careerpilot.rate-limit.forgot-password-per-hour=2",
        "careerpilot.rate-limit.job-finder-refresh-per-minute=1"
})
class RateLimitIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private RateLimitService rateLimitService;

    @Autowired
    private SecurityProperties securityProperties;

    @MockBean
    private JobFinderService jobFinderService;

    @BeforeEach
    void setUp() {
        rateLimitService.reset();
        when(jobFinderService.search(any())).thenReturn(new JobFinderDtos.SearchResponse(
                null,
                List.of(),
                List.of(),
                new JobFinderDtos.SearchCounts(0, 0, 0, 0),
                null,
                null
        ));
    }

    @Test
    void loginShouldReturn429WithRetryAfterWhenLimitExceeded() throws Exception {
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/auth/login")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"nobody@example.com\",\"password\":\"WrongPass1!\"}"))
                    .andExpect(status().isUnauthorized());
        }

        mockMvc.perform(post("/api/auth/login")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"password\":\"WrongPass1!\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER))
                .andExpect(jsonPath("$.status").value(429));
    }

    @Test
    void forgotPasswordShouldReturn429WhenLimitExceeded() throws Exception {
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(post("/api/auth/forgot-password")
                            .with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"user@example.com\"}"))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/auth/forgot-password")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));
    }

    @Test
    void jobFinderLiveRefreshShouldBeRateLimitedWithoutBlockingCachedSearch() throws Exception {
        MvcResult reg = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"RL User\",\"email\":\"rluser@example.com\",\"password\":\"Password123!\",\"confirmPassword\":\"Password123!\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie cookie = reg.getResponse().getCookie(securityProperties.getCookieName());

        MvcResult resumeRes = mockMvc.perform(post("/api/resumes")
                        .with(csrf())
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"RL Resume\",\"text\":\"B.Tech Computer Science 2026 Java Spring Boot SQL MySQL backend engineering resume.\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String resumeId = resumeRes.getResponse().getContentAsString().replaceAll(".*\"id\":(\\d+).*", "$1");

        // First live refresh allowed
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf())
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"refresh\":true}"))
                .andExpect(status().isOk());

        // Second live refresh within 1 minute -> 429
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf())
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"refresh\":true}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists(HttpHeaders.RETRY_AFTER));

        // Cached search (refresh: false) MUST remain allowed
        mockMvc.perform(post("/api/job-finder/search")
                        .with(csrf())
                        .cookie(cookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"resumeId\":" + resumeId + ",\"refresh\":false}"))
                .andExpect(status().isOk());
    }
}
