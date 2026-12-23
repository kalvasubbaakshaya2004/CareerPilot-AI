package com.careerpilot.skill;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/skills")
public class SkillController {

    private final SkillService service;

    public SkillController(SkillService service) {
        this.service = service;
    }

    @GetMapping
    public List<SkillDtos.SkillResponse> listSkills(@RequestParam(required = false) SkillCategory category) {
        return service.listSkills(category);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SkillDtos.SkillResponse createSkill(@Valid @RequestBody SkillDtos.SkillRequest request) {
        return service.createSkill(request);
    }

    @PutMapping("/{id}")
    public SkillDtos.SkillResponse updateSkill(@PathVariable Long id, @Valid @RequestBody SkillDtos.SkillRequest request) {
        return service.updateSkill(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSkill(@PathVariable Long id) {
        service.deleteSkill(id);
    }

    @GetMapping("/{id}/logs")
    public List<SkillDtos.LearningLogResponse> listLogs(@PathVariable Long id) {
        return service.listLogs(id);
    }

    @PostMapping("/{id}/logs")
    @ResponseStatus(HttpStatus.CREATED)
    public SkillDtos.LearningLogResponse addLog(
            @PathVariable Long id,
            @Valid @RequestBody SkillDtos.LogProgressRequest request) {
        return service.addLog(id, request);
    }

    @PostMapping("/{id}/roadmap")
    public SkillDtos.SkillResponse generateRoadmap(@PathVariable Long id) {
        return service.generateRoadmap(id);
    }
}

