package com.careerpilot.interview;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/interviews")
public class InterviewController {

    private final InterviewService service;

    public InterviewController(InterviewService service) {
        this.service = service;
    }

    @GetMapping("/catalog")
    public InterviewCatalog.CatalogResponse getCatalog() {
        return service.getCatalog();
    }

    @GetMapping("/sessions")
    public List<InterviewDtos.SessionResponse> listSessions() {
        return service.listSessions();
    }

    @GetMapping("/sessions/{id}")
    public InterviewDtos.SessionResponse getSession(@PathVariable Long id) {
        return service.getSession(id);
    }

    @GetMapping("/sessions/{id}/report")
    public InterviewDtos.SessionReportResponse getSessionReport(@PathVariable Long id) {
        return service.getSessionReport(id);
    }

    @GetMapping("/grounding-preview")
    public InterviewDtos.GroundingSummary groundingPreview(@RequestParam(required = false) Long resumeId) {
        return service.previewGrounding(resumeId);
    }

    @PostMapping("/sessions")
    @ResponseStatus(HttpStatus.CREATED)
    public InterviewDtos.SessionResponse createSession(@Valid @RequestBody InterviewDtos.CreateSessionRequest request) {
        return service.createSession(request);
    }

    @PostMapping("/sessions/{id}/next")
    public InterviewDtos.SessionResponse generateNextQuestion(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid InterviewDtos.NextQuestionRequest request) {
        return service.generateNextQuestion(id, request);
    }

    @PostMapping("/sessions/{id}/complete")
    public InterviewDtos.SessionResponse completeSession(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid InterviewDtos.CompleteSessionRequest request) {
        return service.completeSession(id, request);
    }

    @PostMapping("/questions/{questionId}/hint")
    public InterviewDtos.HintResponse revealHint(@PathVariable Long questionId) {
        return service.revealHint(questionId);
    }

    @PostMapping("/questions/{questionId}/evaluate")
    public InterviewDtos.QuestionResponse evaluateAnswer(
            @PathVariable Long questionId,
            @Valid @RequestBody InterviewDtos.EvaluateAnswerRequest request) {
        return service.evaluateAnswer(questionId, request);
    }

    @DeleteMapping("/sessions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSession(@PathVariable Long id) {
        service.deleteSession(id);
    }
}
