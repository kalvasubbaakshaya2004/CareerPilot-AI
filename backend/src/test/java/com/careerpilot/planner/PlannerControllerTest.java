package com.careerpilot.planner;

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

import java.time.LocalDate;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PlannerControllerTest {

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
        user.setFullName("Planner Test User");
        user.setEmail("plannertest@example.com");
        user.setPasswordHash(passwordEncoder.encode("Password123!"));
        user = userRepository.save(user);
        bearerToken = "Bearer " + jwtService.generateToken(user, false);
    }

    @Test
    void manualTasksAndAiPlanShouldSucceed() throws Exception {
        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJson(anyString(), anyString())).thenReturn(
                """
                {
                  "tasks": [
                    {
                      "title": "Solve 2 Graph BFS/DFS problems",
                      "description": "Focus on time/space complexity explanations.",
                      "category": "CODING_PRACTICE",
                      "priority": "HIGH",
                      "estimatedMinutes": 60
                    }
                  ]
                }
                """
        );

        String today = LocalDate.now().toString();
        String created = mockMvc.perform(post("/api/planner/tasks")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("""
                                {
                                  "title": "Tailor resume for Acme",
                                  "taskDate": "%s",
                                  "category": "RESUME_TAILORING",
                                  "priority": "HIGH",
                                  "estimatedMinutes": 45
                                }
                                """, today)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.completed").value(false))
                .andReturn().getResponse().getContentAsString();

        Long id = objectMapper.readTree(created).get("id").asLong();

        mockMvc.perform(patch("/api/planner/tasks/{id}/toggle", id).header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completed").value(true));

        mockMvc.perform(post("/api/planner/ai-plan")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"taskDate\":\"%s\",\"availableHours\":2,\"focusGoal\":\"DSA prep\"}", today)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$[0].aiGenerated").value(true));

        mockMvc.perform(get("/api/dashboard").header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.todayTaskCount").value(2))
                .andExpect(jsonPath("$.todayCompletedCount").value(1));
    }
}

