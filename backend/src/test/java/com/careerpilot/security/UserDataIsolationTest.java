package com.careerpilot.security;

import com.careerpilot.interview.InterviewSession;
import com.careerpilot.interview.InterviewSessionRepository;
import com.careerpilot.resume.Resume;
import com.careerpilot.resume.ResumeRepository;
import com.careerpilot.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class UserDataIsolationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private SecurityProperties securityProperties;

    @Autowired
    private ResumeRepository resumeRepository;

    @Autowired
    private InterviewSessionRepository interviewSessionRepository;

    @Autowired
    private UserRepository userRepository;

    private Cookie registerAndGetCookie(String name, String email) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/auth/register")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                  "fullName": "%s",
                                  "email": "%s",
                                  "password": "Password123!",
                                  "confirmPassword": "Password123!"
                                }
                                """, name, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return res.getResponse().getCookie(securityProperties.getCookieName());
    }

    @Test
    void userACreatedRecordsShouldNotBeAccessibleToUserB() throws Exception {
        Cookie cookieA = registerAndGetCookie("User A", "usera@example.com");
        Cookie cookieB = registerAndGetCookie("User B", "userb@example.com");

        // Legacy unclaimed record (user_id IS NULL) must not leak to either user
        Resume legacy = new Resume();
        legacy.setTitle("Legacy Unclaimed Resume");
        legacy.setExtractedText("Legacy resume extracted text content over 30 characters.");
        Resume savedLegacy = resumeRepository.save(legacy);

        // User A creates a job application
        String jobJson = mockMvc.perform(post("/api/jobs")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"company\":\"Stripe\",\"roleTitle\":\"Backend Engineer\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long jobId = objectMapper.readTree(jobJson).get("id").asLong();

        // User A creates a resume
        String resumeJson = mockMvc.perform(post("/api/resumes")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"User A Resume\",\"text\":\"Java Spring Boot MySQL developer with 4 years backend experience.\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long resumeId = objectMapper.readTree(resumeJson).get("id").asLong();

        // User A creates a skill
        String skillJson = mockMvc.perform(post("/api/skills")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kubernetes\",\"category\":\"CLOUD_DEVOPS\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long skillId = objectMapper.readTree(skillJson).get("id").asLong();

        // User A creates a planner task
        String today = LocalDate.now().toString();
        String taskJson = mockMvc.perform(post("/api/planner/tasks")
                        .with(csrf()).cookie(cookieA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"title\":\"Prep SQL\",\"taskDate\":\"%s\"}", today)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Long taskId = objectMapper.readTree(taskJson).get("id").asLong();

        // User A owns an interview session
        InterviewSession sessionA = new InterviewSession();
        sessionA.setUser(userRepository.findByEmailIgnoreCase("usera@example.com").orElseThrow());
        sessionA.setTargetRole("Java Backend Engineer");
        sessionA.setDifficulty("JUNIOR");
        sessionA.setFocusArea("MIXED");
        sessionA = interviewSessionRepository.save(sessionA);

        // User B sees empty lists and empty dashboard
        mockMvc.perform(get("/api/jobs").cookie(cookieB)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/resumes").cookie(cookieB)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/interviews/sessions").cookie(cookieB)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/skills").cookie(cookieB)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/planner/tasks").param("date", today).cookie(cookieB))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mockMvc.perform(get("/api/dashboard").cookie(cookieB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resumeCount").value(0))
                .andExpect(jsonPath("$.skillCount").value(0))
                .andExpect(jsonPath("$.todayTaskCount").value(0));

        // User B cannot access/mutate/delete User A's records or legacy unclaimed records
        mockMvc.perform(get("/api/jobs/{id}", jobId).cookie(cookieB)).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/jobs/{id}", jobId).with(csrf()).cookie(cookieB)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/resumes/{id}", resumeId).cookie(cookieB)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/resumes/{id}", savedLegacy.getId()).cookie(cookieA)).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/resumes/{id}", resumeId).with(csrf()).cookie(cookieB)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/skills/{id}/logs", skillId).cookie(cookieB)).andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/planner/tasks/{id}/toggle", taskId).with(csrf()).cookie(cookieB)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/interviews/sessions/{id}", sessionA.getId()).cookie(cookieB)).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/interviews/sessions/{id}", sessionA.getId()).with(csrf()).cookie(cookieB)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/interviews/grounding-preview").param("resumeId", String.valueOf(resumeId)).cookie(cookieB)).andExpect(status().isNotFound());

        // User B can create a skill with the same name as User A (per-user uniqueness)
        mockMvc.perform(post("/api/skills")
                        .with(csrf()).cookie(cookieB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Kubernetes\",\"category\":\"CLOUD_DEVOPS\"}"))
                .andExpect(status().isCreated());
    }
}
