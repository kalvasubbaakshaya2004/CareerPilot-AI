package com.careerpilot.resume;

import com.careerpilot.ai.GeminiAiClient;
import com.careerpilot.security.JwtService;
import com.careerpilot.user.User;
import com.careerpilot.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ResumeServiceAndControllerTest {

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
        user.setFullName("Resume Test User");
        user.setEmail("resumetest@example.com");
        user.setPasswordHash(passwordEncoder.encode("Password123!"));
        user = userRepository.save(user);
        bearerToken = "Bearer " + jwtService.generateToken(user, false);
    }

    @Test
    void uploadPdfAnalyzeAndCompareWithJdShouldSucceed() throws Exception {
        when(geminiAiClient.providerName()).thenReturn("gemini");
        when(geminiAiClient.isConfigured()).thenReturn(true);
        when(geminiAiClient.generateJson(anyString(), anyString())).thenReturn(
                """
                ```json
                {
                  "atsScore": 86,
                  "summary": "Strong backend resume with clear Spring Boot and MySQL experience.",
                  "strengths": ["Spring Boot REST APIs", "MySQL optimization"],
                  "weaknesses": ["Missing quantified latency metrics"],
                  "suggestions": ["Add p95 latency improvements"],
                  "extractedSkills": ["Java", "Spring Boot", "MySQL"]
                }
                ```
                """,
                """
                {
                  "matchScore": 82,
                  "summary": "Good alignment for Senior Backend Engineer.",
                  "matchedSkills": ["Java", "Spring Boot", "MySQL"],
                  "missingSkills": ["Kafka"],
                  "keywordGaps": ["Event-driven architecture"],
                  "tailoringAdvice": ["Highlight distributed messaging experience"],
                  "coverLetterPoints": "- 5 years building Java Spring Boot services\\n- Production MySQL tuning"
                }
                """
        );

        byte[] pdfBytes = createSamplePdf("Jane Doe - Senior Java Developer with Spring Boot, MySQL, and REST API experience.");
        MockMultipartFile pdfFile = new MockMultipartFile(
                "file", "jane_resume.pdf", "application/pdf", pdfBytes
        );

        String uploadRes = mockMvc.perform(multipart("/api/resumes/upload")
                        .file(pdfFile)
                        .param("title", "Jane Java Resume")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Jane Java Resume"))
                .andReturn().getResponse().getContentAsString();

        Long resumeId = objectMapper.readTree(uploadRes).get("id").asLong();

        mockMvc.perform(post("/api/resumes/{id}/analyze", resumeId)
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetRole\":\"Senior Backend Engineer\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.atsScore").value(86))
                .andExpect(jsonPath("$.extractedSkills", hasItem("Spring Boot")));

        ResumeDtos.CompareRequest compareReq = new ResumeDtos.CompareRequest(
                resumeId,
                null,
                "Senior Backend Engineer",
                "CloudScale",
                "We need a Senior Backend Engineer skilled in Java, Spring Boot, MySQL, and Kafka event streaming."
        );

        mockMvc.perform(post("/api/comparisons")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(compareReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.matchScore").value(82))
                .andExpect(jsonPath("$.missingSkills", hasItem("Kafka")));

        mockMvc.perform(get("/api/comparisons").header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].resumeId").value(resumeId))
                .andExpect(jsonPath("$[0].targetCompany").value("CloudScale"));
    }

    @Test
    void uploadDocxTxtCreateFromTextAndDeleteShouldSucceed() throws Exception {
        byte[] docxBytes = createSampleDocx("Aarav Sharma - Java Spring Boot Developer with MySQL, Docker, and REST APIs.");
        MockMultipartFile docxFile = new MockMultipartFile(
                "file",
                "aarav_cv.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                docxBytes
        );

        String docxRes = mockMvc.perform(multipart("/api/resumes/upload")
                        .file(docxFile)
                        .param("title", "DOCX Resume")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("DOCX Resume"))
                .andReturn().getResponse().getContentAsString();
        Long docxId = objectMapper.readTree(docxRes).get("id").asLong();

        MockMultipartFile txtFile = new MockMultipartFile(
                "file",
                "resume.txt",
                "text/plain",
                "Meera Nair - Full Stack React and Spring Boot Engineer with MySQL experience.".getBytes()
        );
        mockMvc.perform(multipart("/api/resumes/upload")
                        .file(txtFile)
                        .header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("resume.txt"));

        ResumeDtos.ResumeTextRequest textReq = new ResumeDtos.ResumeTextRequest(
                "Pasted Text Resume",
                "Backend software engineer skilled in Java 19, Spring Security, JPA, and REST API testing."
        );
        mockMvc.perform(post("/api/resumes")
                        .header(HttpHeaders.AUTHORIZATION, bearerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(textReq)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Pasted Text Resume"));

        mockMvc.perform(delete("/api/resumes/{id}", docxId)
                        .header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/resumes/{id}", docxId)
                        .header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldRejectUnsupportedResumeFormat() throws Exception {
        MockMultipartFile badFile = new MockMultipartFile(
                "file", "malware.exe", "application/octet-stream", "binary data here for test".getBytes()
        );
        mockMvc.perform(multipart("/api/resumes/upload").file(badFile).header(HttpHeaders.AUTHORIZATION, bearerToken))
                .andExpect(status().isBadRequest());
    }

    private byte[] createSamplePdf(String text) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(50, 700);
                cs.showText(text);
                cs.endText();
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    private byte[] createSampleDocx(String text) throws Exception {
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFParagraph para = doc.createParagraph();
            XWPFRun run = para.createRun();
            run.setText(text);
            doc.write(out);
            return out.toByteArray();
        }
    }
}

