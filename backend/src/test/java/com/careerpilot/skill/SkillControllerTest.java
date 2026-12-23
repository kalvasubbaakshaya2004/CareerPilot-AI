package com.careerpilot.skill;

import com.careerpilot.ai.GeminiAiClient;
import com.careerpilot.security.JwtService;
import com.careerpilot.user.User;
import com.careerpilot.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SkillControllerTest {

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

    @MockBean
    private GeminiAiClient geminiAiClient;

    private String bearerToken;

    @BeforeEach
    void setUpAuth() {
        User user = new User();
        user.setFullName("Skill Test User");
        user.setEmail("skilltest@example.com");
        user.setPasswordHash(passwordEncoder.encode("Password123!"));
        user = userRepository.save(user);
        bearerToken = "Bearer " + jwtService.generateToken(user, false);
    }

    @Test
    void skillLifecycleLogsAndRoadmapShouldSucceed() throws Exception {
        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJson(anyString(), anyString())).thenReturn(
                """
                {
                  "overview": "Structured Kubernetes mastery plan.",
                  "milestones": ["Pods & Deployments", "Services & Ingress", "Helm & Observability"],
                  "freeResources": ["Kubernetes Official Docs", "KodeKloud Free Labs"],
                  "practiceProject": "Deploy a Spring Boot + MySQL app on kind."
                }
                """
        );

        String created = mockMvc.perform(post("/api/skills")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Kubernetes",
                                  "category": "CLOUD_DEVOPS",
                                  "currentLevel": 2,
                                  "targetLevel": 4,
                                  "status": "LEARNING",
                                  "targetHours": 25.0
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Kubernetes"))
                .andReturn().getResponse().getContentAsString();

        Long skillId = objectMapper.readTree(created).get("id").asLong();

        // Duplicate skill should fail with 400
        mockMvc.perform(post("/api/skills")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"kubernetes\"}"))
                .andExpect(status().isBadRequest());

        // Add learning log
        mockMvc.perform(post("/api/skills/{id}/logs", skillId)
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "hoursSpent": 2.5,
                                  "topic": "Deployments and ReplicaSets",
                                  "notes": "Practiced rolling updates"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.hoursSpent").value(2.5));

        mockMvc.perform(get("/api/skills").header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].hoursLogged").value(2.5));

        mockMvc.perform(post("/api/skills/{id}/roadmap", skillId).header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiRoadmap").value(org.hamcrest.Matchers.containsString("Pods & Deployments")));
    }
}

