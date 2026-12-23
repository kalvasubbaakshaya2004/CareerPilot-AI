package com.careerpilot.planner;

import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/planner")
public class PlannerController {

    private final PlannerService service;

    public PlannerController(PlannerService service) {
        this.service = service;
    }

    @GetMapping("/tasks")
    public List<PlannerDtos.TaskResponse> listTasks(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.listTasks(date);
    }

    @GetMapping("/tasks/range")
    public List<PlannerDtos.TaskResponse> listRange(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        return service.listRange(start, end);
    }

    @PostMapping("/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public PlannerDtos.TaskResponse createTask(@Valid @RequestBody PlannerDtos.TaskRequest request) {
        return service.createTask(request);
    }

    @PutMapping("/tasks/{id}")
    public PlannerDtos.TaskResponse updateTask(@PathVariable Long id, @Valid @RequestBody PlannerDtos.TaskRequest request) {
        return service.updateTask(id, request);
    }

    @PatchMapping("/tasks/{id}/toggle")
    public PlannerDtos.TaskResponse toggleTask(@PathVariable Long id) {
        return service.toggleTask(id);
    }

    @DeleteMapping("/tasks/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteTask(@PathVariable Long id) {
        service.deleteTask(id);
    }

    @PostMapping("/ai-plan")
    @ResponseStatus(HttpStatus.CREATED)
    public List<PlannerDtos.TaskResponse> generateAiPlan(@Valid @RequestBody(required = false) PlannerDtos.AiPlanRequest request) {
        return service.generateAiPlan(request);
    }
}

