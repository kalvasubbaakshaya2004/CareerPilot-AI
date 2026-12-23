package com.careerpilot.ai;

import com.careerpilot.common.AiServiceException;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "careerpilot.ai.provider=groq",
        "careerpilot.ai.fallback-providers=openrouter,gemini"
})
@Transactional
class AiFallbackIntegrationTest {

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
    private GroqAiClient groqAiClient;

    @MockBean
    private OpenRouterAiClient openRouterAiClient;

    @MockBean
    private GeminiAiClient geminiAiClient;

    private String bearerToken;

    @BeforeEach
    void setUpAuth() {
        User user = new User();
        user.setFullName("Fallback Test User");
        user.setEmail("fallbacktest@example.com");
        user.setPasswordHash(passwordEncoder.encode("Password123!"));
        user = userRepository.save(user);
        bearerToken = "Bearer " + jwtService.generateToken(user, false);
    }

    @Test
    void resumeAnalyzeEndpointShouldFallbackFromGroqToOpenRouterToGemini() throws Exception {
        when(groqAiClient.providerName()).thenReturn("groq");
        when(groqAiClient.isConfigured()).thenReturn(true);
        when(groqAiClient.generateJson(anyString(), anyString()))
                .thenThrow(new AiServiceException("Groq 503", HttpStatus.SERVICE_UNAVAILABLE));

        when(openRouterAiClient.providerName()).thenReturn("openrouter");
        when(openRouterAiClient.isConfigured()).thenReturn(true);
        when(openRouterAiClient.generateJson(anyString(), anyString()))
                .thenThrow(new AiServiceException("OpenRouter 429", HttpStatus.TOO_MANY_REQUESTS));

        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJson(anyString(), anyString())).thenReturn(
                """
                {
                  "atsScore": 89,
                  "summary": "Strong Java backend profile verified via fallback.",
                  "strengths": ["Java 19", "Spring Boot"],
                  "weaknesses": ["Add scale metrics"],
                  "suggestions": ["Include p95 latency numbers"],
                  "extractedSkills": ["Java", "Spring Boot", "MySQL"]
                }
                """
        );

        String createBody = """
                {
                  "title": "Fallback Integration Resume",
                  "text": "Senior Java Developer with 6 years of Spring Boot, MySQL, and REST API architecture experience."
                }
                """;
        String createdJson = mockMvc.perform(post("/api/resumes")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        Long resumeId = objectMapper.readTree(createdJson).get("id").asLong();

        mockMvc.perform(post("/api/resumes/{id}/analyze", resumeId)
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetRole\":\"Senior Java Engineer\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atsScore").value(89))
                .andExpect(jsonPath("$.extractedSkills", hasItem("Spring Boot")));

        mockMvc.perform(get("/api/dashboard").header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aiStatus.provider").value("groq"))
                .andExpect(jsonPath("$.aiStatus.configured").value(true))
                .andExpect(jsonPath("$.aiStatus.fallbackProviders[0]").value("openrouter"))
                .andExpect(jsonPath("$.aiStatus.fallbackProviders[1]").value("gemini"));

        verify(groqAiClient).generateJson(anyString(), anyString());
        verify(openRouterAiClient).generateJson(anyString(), anyString());
        verify(geminiAiClient).generateJson(anyString(), anyString());
    }
}
