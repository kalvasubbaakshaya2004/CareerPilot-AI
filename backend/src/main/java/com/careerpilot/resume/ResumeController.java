package com.careerpilot.resume;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api")
public class ResumeController {

    private final ResumeService resumeService;

    public ResumeController(ResumeService resumeService) {
        this.resumeService = resumeService;
    }

    @GetMapping("/resumes")
    public List<ResumeDtos.ResumeResponse> listResumes() {
        return resumeService.listResumes();
    }

    @GetMapping("/resumes/{id}")
    public ResumeDtos.ResumeResponse getResume(@PathVariable Long id) {
        return resumeService.getResume(id);
    }

    @PostMapping(value = "/resumes/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ResumeDtos.ResumeResponse uploadResume(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String title) {
        return resumeService.uploadResume(file, title);
    }

    @PostMapping("/resumes")
    @ResponseStatus(HttpStatus.CREATED)
    public ResumeDtos.ResumeResponse createFromText(@Valid @RequestBody ResumeDtos.ResumeTextRequest request) {
        return resumeService.createFromText(request);
    }

    @PostMapping("/resumes/{id}/analyze")
    public ResumeDtos.ResumeResponse analyzeResume(
            @PathVariable Long id,
            @Valid @RequestBody(required = false) ResumeDtos.AnalyzeResumeRequest request) {
        String targetRole = request != null ? request.targetRole() : null;
        return resumeService.analyzeResume(id, targetRole);
    }

    @DeleteMapping("/resumes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteResume(@PathVariable Long id) {
        resumeService.deleteResume(id);
    }

    @GetMapping("/comparisons")
    public List<ResumeDtos.ComparisonResponse> listComparisons() {
        return resumeService.listComparisons();
    }

    @PostMapping("/comparisons")
    @ResponseStatus(HttpStatus.CREATED)
    public ResumeDtos.ComparisonResponse compareWithJd(@Valid @RequestBody ResumeDtos.CompareRequest request) {
        return resumeService.compareWithJd(request);
    }
}

