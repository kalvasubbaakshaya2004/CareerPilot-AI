package com.careerpilot.interview;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/interviews")
public class InterviewPhase4CController {

    private final InterviewAnalyticsService analyticsService;
    private final InterviewPrepPlanService prepPlanService;

    public InterviewPhase4CController(
            InterviewAnalyticsService analyticsService,
            InterviewPrepPlanService prepPlanService) {
        this.analyticsService = analyticsService;
        this.prepPlanService = prepPlanService;
    }

    // --- Analytics ---
    @GetMapping("/analytics")
    public InterviewAnalyticsDtos.AnalyticsResponse getAnalytics(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String roleTrack,
            @RequestParam(required = false) String difficulty,
            @RequestParam(required = false) String company,
            @RequestParam(required = false) String mode) {
        return analyticsService.getAnalytics(from, to, roleTrack, difficulty, company, mode);
    }

    @PostMapping("/analytics/revision-task")
    public InterviewPrepPlanDtos.RevisionTaskResponse addRevisionTask(
            @Valid @RequestBody InterviewPrepPlanDtos.RevisionTaskRequest request) {
        return prepPlanService.addWeakTopicRevisionTask(request);
    }

    @PostMapping("/analytics/track-skill")
    public InterviewPrepPlanDtos.TrackSkillResponse trackWeakSkill(
            @Valid @RequestBody InterviewPrepPlanDtos.TrackSkillRequest request) {
        return prepPlanService.trackWeakSkill(request);
    }

    // --- Cross-module Job Context Handoff ---
    @GetMapping("/job-context")
    public InterviewPrepPlanDtos.JobContextResponse getJobContext(
            @RequestParam(required = false) Long jobListingId,
            @RequestParam(required = false) Long jobApplicationId,
            @RequestParam(required = false) Long resumeId) {
        return prepPlanService.getJobContext(jobListingId, jobApplicationId, resumeId);
    }

    // --- Personalized Preparation Plans ---
    @GetMapping("/prep-plans")
    public List<InterviewPrepPlanDtos.PlanResponse> listPlans() {
        return prepPlanService.listPlans();
    }

    @GetMapping("/prep-plans/{id}")
    public InterviewPrepPlanDtos.PlanResponse getPlan(@PathVariable Long id) {
        return prepPlanService.getPlan(id);
    }

    @PostMapping("/prep-plans")
    @ResponseStatus(HttpStatus.CREATED)
    public InterviewPrepPlanDtos.PlanResponse createPlan(
            @Valid @RequestBody InterviewPrepPlanDtos.CreatePlanRequest request) {
        return prepPlanService.createPlan(request);
    }

    @PostMapping("/prep-plans/{id}/regenerate")
    public InterviewPrepPlanDtos.PlanResponse regeneratePlan(@PathVariable Long id) {
        return prepPlanService.regenerateUnfinished(id);
    }

    @PutMapping("/prep-plans/{id}")
    public InterviewPrepPlanDtos.PlanResponse updatePlan(
            @PathVariable Long id,
            @Valid @RequestBody InterviewPrepPlanDtos.UpdatePlanRequest request) {
        return prepPlanService.updatePlan(id, request);
    }

    @DeleteMapping("/prep-plans/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePlan(@PathVariable Long id) {
        prepPlanService.deletePlan(id);
    }

    @PostMapping("/prep-plans/{id}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public InterviewPrepPlanDtos.PlanTaskResponse addTask(
            @PathVariable Long id,
            @Valid @RequestBody InterviewPrepPlanDtos.CreateTaskRequest request) {
        return prepPlanService.addTask(id, request);
    }

    @PutMapping("/prep-plans/{planId}/tasks/{taskId}")
    public InterviewPrepPlanDtos.PlanTaskResponse updateTask(
            @PathVariable Long planId,
            @PathVariable Long taskId,
            @Valid @RequestBody InterviewPrepPlanDtos.UpdateTaskRequest request) {
        return prepPlanService.updateTask(planId, taskId, request);
    }

    @PatchMapping("/prep-plans/{planId}/tasks/{taskId}/toggle")
    public InterviewPrepPlanDtos.PlanTaskResponse toggleTask(
            @PathVariable Long planId,
            @PathVariable Long taskId) {
        return prepPlanService.toggleTask(planId, taskId);
    }

    @DeleteMapping("/prep-plans/{planId}/tasks/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTask(@PathVariable Long planId, @PathVariable Long taskId) {
        prepPlanService.deleteTask(planId, taskId);
    }

    @PostMapping("/prep-plans/{planId}/sync-planner")
    public InterviewPrepPlanDtos.SyncPlannerResponse syncToPlanner(
            @PathVariable Long planId,
            @RequestBody(required = false) InterviewPrepPlanDtos.SyncPlannerRequest request) {
        return prepPlanService.syncToPlanner(planId, request);
    }
}
