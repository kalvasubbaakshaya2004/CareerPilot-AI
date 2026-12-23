package com.careerpilot.job;

import com.careerpilot.common.ResourceNotFoundException;
import com.careerpilot.user.CurrentUserService;
import com.careerpilot.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class JobApplicationService {

    private final JobApplicationRepository repository;
    private final CurrentUserService currentUserService;

    public JobApplicationService(JobApplicationRepository repository, CurrentUserService currentUserService) {
        this.repository = repository;
        this.currentUserService = currentUserService;
    }

    @Transactional(readOnly = true)
    public List<JobDtos.JobResponse> listJobs(JobStatus status, String search) {
        Long userId = currentUserService.requireCurrentUserId();
        String normalizedSearch = (search == null || search.isBlank()) ? null : search.trim();
        return repository.searchJobsByUser(userId, status, normalizedSearch)
                .stream()
                .map(JobDtos.JobResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public JobDtos.JobResponse getJob(Long id) {
        return JobDtos.JobResponse.from(findEntity(id));
    }

    @Transactional(readOnly = true)
    public JobApplication findEntity(Long id) {
        Long userId = currentUserService.requireCurrentUserId();
        return repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Job application not found with id: " + id));
    }

    @Transactional
    public JobDtos.JobResponse createJob(JobDtos.JobRequest request) {
        User user = currentUserService.requireCurrentUser();
        JobApplication entity = new JobApplication();
        entity.setUser(user);
        applyRequest(entity, request);
        return JobDtos.JobResponse.from(repository.save(entity));
    }

    @Transactional
    public JobDtos.JobResponse updateJob(Long id, JobDtos.JobRequest request) {
        JobApplication entity = findEntity(id);
        applyRequest(entity, request);
        return JobDtos.JobResponse.from(repository.save(entity));
    }

    @Transactional
    public JobDtos.JobResponse updateStatus(Long id, JobStatus status) {
        JobApplication entity = findEntity(id);
        entity.setStatus(status);
        return JobDtos.JobResponse.from(repository.save(entity));
    }

    @Transactional
    public void deleteJob(Long id) {
        JobApplication entity = findEntity(id);
        repository.delete(entity);
    }

    @Transactional(readOnly = true)
    public JobDtos.JobStatsResponse getStats() {
        Long userId = currentUserService.requireCurrentUserId();
        Map<String, Long> byStatus = new LinkedHashMap<>();
        for (JobStatus st : JobStatus.values()) {
            byStatus.put(st.name(), repository.countByUserIdAndStatus(userId, st));
        }
        long total = repository.countByUserId(userId);
        long active = byStatus.getOrDefault("APPLIED", 0L)
                + byStatus.getOrDefault("SCREENING", 0L)
                + byStatus.getOrDefault("INTERVIEW", 0L);
        return new JobDtos.JobStatsResponse(
                total,
                byStatus,
                active,
                byStatus.getOrDefault("INTERVIEW", 0L),
                byStatus.getOrDefault("OFFER", 0L)
        );
    }

    private void applyRequest(JobApplication entity, JobDtos.JobRequest request) {
        entity.setCompany(request.company().trim());
        entity.setRoleTitle(request.roleTitle().trim());
        entity.setJobUrl(trimOrNull(request.jobUrl()));
        entity.setLocation(trimOrNull(request.location()));
        entity.setWorkMode(request.workMode() != null ? request.workMode() : WorkMode.REMOTE);
        entity.setSalaryRange(trimOrNull(request.salaryRange()));
        entity.setStatus(request.status() != null ? request.status() : JobStatus.WISHLIST);
        entity.setPriority(request.priority() != null ? request.priority() : Priority.MEDIUM);
        entity.setAppliedDate(request.appliedDate());
        entity.setDeadlineDate(request.deadlineDate());
        entity.setJobDescription(trimOrNull(request.jobDescription()));
        entity.setNotes(trimOrNull(request.notes()));
    }

    private static String trimOrNull(String val) {
        if (val == null || val.isBlank()) return null;
        return val.trim();
    }
}

