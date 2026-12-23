package com.careerpilot.assistant;

import com.careerpilot.ai.GeminiAiClient;
import com.careerpilot.security.JwtService;
import com.careerpilot.skill.Skill;
import com.careerpilot.skill.SkillCategory;
import com.careerpilot.skill.SkillRepository;
import com.careerpilot.user.User;
import com.careerpilot.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AssistantControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private SkillRepository skillRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @MockBean
    private GeminiAiClient geminiAiClient;

    private String tokenUserA;
    private User userA;
    private User userB;

    @BeforeEach
    void setUp() {
        userA = new User();
        userA.setFullName("Ananya Rao");
        userA.setEmail("ananya.assist@example.com");
        userA.setPasswordHash(passwordEncoder.encode("Password123!"));
        userA = userRepository.save(userA);
        tokenUserA = "Bearer " + jwtService.generateToken(userA, false);

        userB = new User();
        userB.setFullName("Other Secret User");
        userB.setEmail("other.assist@example.com");
        userB.setPasswordHash(passwordEncoder.encode("Password123!"));
        userB = userRepository.save(userB);

        Skill skillA = new Skill();
        skillA.setUser(userA);
        skillA.setName("Spring Boot");
        skillA.setCategory(SkillCategory.FRAMEWORK);
        skillRepository.save(skillA);

        Skill skillB = new Skill();
        skillB.setUser(userB);
        skillB.setName("SecretRustInternal");
        skillB.setCategory(SkillCategory.LANGUAGE);
        skillRepository.save(skillB);
    }

    @Test
    void assistantRequiresAuthAndIsolatesContextPerUser() throws Exception {
        mockMvc.perform(post("/api/assistant/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Help me plan this week\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/assistant/chat")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Help me plan this week\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/assistant/chat")
                        .header(HttpHeaders.AUTHORIZATION, tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"   \"}"))
                .andExpect(status().isBadRequest());

        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJson(anyString(), anyString())).thenReturn("""
                {
                  "reply": "Focus on deepening Spring Boot REST testing and system design fundamentals this week.",
                  "suggestedActions": ["Build an integration test suite", "Log 3h on Spring Boot"]
                }
                """);

        mockMvc.perform(post("/api/assistant/chat")
                        .header(HttpHeaders.AUTHORIZATION, tokenUserA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"What should I focus on next?\",\"focusArea\":\"SKILL_ROADMAP\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply").value("Focus on deepening Spring Boot REST testing and system design fundamentals this week."))
                .andExpect(jsonPath("$.suggestedActions", hasItem("Build an integration test suite")))
                .andExpect(jsonPath("$.contextUsed", hasItem("Profile")))
                .andExpect(jsonPath("$.contextUsed", hasItem("Skills (1)")));

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        verify(geminiAiClient).generateJson(anyString(), promptCaptor.capture());
        assertThat(promptCaptor.getValue()).contains("Spring Boot");
        assertThat(promptCaptor.getValue()).doesNotContain("SecretRustInternal");
        assertThat(promptCaptor.getValue()).doesNotContain("Other Secret User");
    }
}
