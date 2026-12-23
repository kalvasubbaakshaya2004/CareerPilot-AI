package com.careerpilot.job;

import com.careerpilot.security.JwtService;
import com.careerpilot.user.User;
import com.careerpilot.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class JobApplicationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private String bearerToken;

    @BeforeEach
    void setUpAuth() {
        User user = new User();
        user.setFullName("Job Test User");
        user.setEmail("jobtest@example.com");
        user.setPasswordHash(passwordEncoder.encode("Password123!"));
        user = userRepository.save(user);
        bearerToken = "Bearer " + jwtService.generateToken(user, false);
    }

    @Test
    void crudAndStatsWorkflowShouldSucceed() throws Exception {
        JobDtos.JobRequest createReq = new JobDtos.JobRequest(
                "Acme Cloud",
                "Senior Java Engineer",
                "https://acme.example/jobs/1",
                "Remote",
                WorkMode.REMOTE,
                "$150k-$180k",
                JobStatus.APPLIED,
                Priority.HIGH,
                LocalDate.now(),
                LocalDate.now().plusDays(10),
                "Looking for Java 19, Spring Boot, MySQL, and Kubernetes expertise.",
                "Applied via referral"
        );

        String createdJson = mockMvc.perform(post("/api/jobs")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.company").value("Acme Cloud"))
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andReturn().getResponse().getContentAsString();

        Long id = objectMapper.readTree(createdJson).get("id").asLong();

        mockMvc.perform(get("/api/jobs").header(HttpHeaders.AUTHORIZATION, bearerToken).param("search", "Acme"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].roleTitle").value("Senior Java Engineer"));

        mockMvc.perform(patch("/api/jobs/{id}/status", id)
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INTERVIEW\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INTERVIEW"));

        mockMvc.perform(get("/api/jobs/stats").header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.interviews").value(1));

        mockMvc.perform(delete("/api/jobs/{id}", id).header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/jobs/{id}", id).header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRejectBlankCompanyWithValidationError() throws Exception {
        JobDtos.JobRequest invalidReq = new JobDtos.JobRequest(
                "   ", "Backend Engineer", null, null, null, null, null, null, null, null, null, null
        );

        mockMvc.perform(post("/api/jobs")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(invalidReq)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.company").exists());
    }

    @Test
    void fullUpdateAndStatusFilterShouldPersistChanges() throws Exception {
        JobDtos.JobRequest initialReq = new JobDtos.JobRequest(
                "Nimbus Labs",
                "Junior Java Engineer",
                null,
                "Pune",
                WorkMode.HYBRID,
                "12 LPA",
                JobStatus.WISHLIST,
                Priority.LOW,
                null,
                LocalDate.now().plusDays(7),
                "Initial JD",
                "Saved role"
        );

        String createdJson = mockMvc.perform(post("/api/jobs")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(initialReq)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long id = objectMapper.readTree(createdJson).get("id").asLong();

        JobDtos.JobRequest updateReq = new JobDtos.JobRequest(
                "Nimbus Cloud Labs",
                "Java Backend Engineer",
                "https://nimbus.example/careers/42",
                "Remote",
                WorkMode.REMOTE,
                "16 LPA",
                JobStatus.SCREENING,
                Priority.HIGH,
                LocalDate.now(),
                LocalDate.now().plusDays(14),
                "Updated Spring Boot and MySQL job description.",
                "Completed coding assessment"
        );

        mockMvc.perform(put("/api/jobs/{id}", id)
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(updateReq)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.company").value("Nimbus Cloud Labs"))
                .andExpect(jsonPath("$.status").value("SCREENING"))
                .andExpect(jsonPath("$.workMode").value("REMOTE"))
                .andExpect(jsonPath("$.priority").value("HIGH"));

        mockMvc.perform(get("/api/jobs")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .param("status", "SCREENING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(id));

        mockMvc.perform(get("/api/jobs/stats").header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activeApplications").value(1))
                .andExpect(jsonPath("$.byStatus.SCREENING").value(1));
    }
}

