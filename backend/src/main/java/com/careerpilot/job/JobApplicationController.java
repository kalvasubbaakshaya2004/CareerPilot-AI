package com.careerpilot.job;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/jobs")
public class JobApplicationController {

    private final JobApplicationService service;

    public JobApplicationController(JobApplicationService service) {
        this.service = service;
    }

    @GetMapping
    public List<JobDtos.JobResponse> listJobs(
            @RequestParam(required = false) JobStatus status,
            @RequestParam(required = false) String search) {
        return service.listJobs(status, search);
    }

    @GetMapping("/stats")
    public JobDtos.JobStatsResponse getStats() {
        return service.getStats();
    }

    @GetMapping("/{id}")
    public JobDtos.JobResponse getJob(@PathVariable Long id) {
        return service.getJob(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JobDtos.JobResponse createJob(@Valid @RequestBody JobDtos.JobRequest request) {
        return service.createJob(request);
    }

    @PutMapping("/{id}")
    public JobDtos.JobResponse updateJob(@PathVariable Long id, @Valid @RequestBody JobDtos.JobRequest request) {
        return service.updateJob(id, request);
    }

    @PatchMapping("/{id}/status")
    public JobDtos.JobResponse updateStatus(@PathVariable Long id, @Valid @RequestBody JobDtos.StatusUpdateRequest request) {
        return service.updateStatus(id, request.status());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteJob(@PathVariable Long id) {
        service.deleteJob(id);
    }
}

