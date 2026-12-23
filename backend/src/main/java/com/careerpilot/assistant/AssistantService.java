package com.careerpilot.assistant;

import com.careerpilot.ai.AiCareerService;
import com.careerpilot.job.JobApplication;
import com.careerpilot.job.JobApplicationRepository;
import com.careerpilot.resume.Resume;
import com.careerpilot.resume.ResumeRepository;
import com.careerpilot.skill.Skill;
import com.careerpilot.skill.SkillRepository;
import com.careerpilot.user.CurrentUserService;
import com.careerpilot.user.ProfileDtos;
import com.careerpilot.user.ProfileService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class AssistantService {

    private final CurrentUserService currentUserService;
    private final ProfileService profileService;
    private final JobApplicationRepository jobRepository;
    private final ResumeRepository resumeRepository;
    private final SkillRepository skillRepository;
    private final AiCareerService aiCareerService;

    public AssistantService(
            CurrentUserService currentUserService,
            ProfileService profileService,
            JobApplicationRepository jobRepository,
            ResumeRepository resumeRepository,
            SkillRepository skillRepository,
            AiCareerService aiCareerService) {
        this.currentUserService = currentUserService;
        this.profileService = profileService;
        this.jobRepository = jobRepository;
        this.resumeRepository = resumeRepository;
        this.skillRepository = skillRepository;
        this.aiCareerService = aiCareerService;
    }

    @Transactional(readOnly = true)
    public AssistantDtos.ChatResponse chat(AssistantDtos.ChatRequest request) {
        Long userId = currentUserService.requireCurrentUserId();
        ProfileDtos.ProfileResponse profile = profileService.getCurrentProfile();
        List<JobApplication> jobs = jobRepository.findByUserIdOrderByUpdatedAtDesc(userId);
        List<Resume> resumes = resumeRepository.findAllByUserIdOrderByUpdatedAtDesc(userId);
        List<Skill> skills = skillRepository.findAllByUserIdOrderByUpdatedAtDesc(userId);

        List<String> contextUsed = new ArrayList<>();
        StringBuilder context = new StringBuilder();

        context.append("User: ").append(profile.fullName());
        if (profile.headline() != null && !profile.headline().isBlank()) {
            context.append(" (").append(profile.headline()).append(")");
        }
        context.append("\nExperience Level: ")
                .append(profile.experienceLevel() != null ? profile.experienceLevel() : "Not specified");
        if (profile.targetRoles() != null && !profile.targetRoles().isEmpty()) {
            context.append("\nTarget Roles: ").append(String.join(", ", profile.targetRoles()));
        }
        if (profile.skills() != null && !profile.skills().isEmpty()) {
            context.append("\nProfile Skills: ").append(String.join(", ", profile.skills()));
        }
        if (profile.careerGoals() != null && !profile.careerGoals().isBlank()) {
            context.append("\nCareer Goals: ").append(profile.careerGoals());
        }
        contextUsed.add("Profile");

        if (!resumes.isEmpty()) {
            Resume latest = resumes.get(0);
            context.append("\nResumes Saved: ").append(resumes.size())
                    .append(" (Latest: ").append(latest.getTitle());
            if (latest.getAtsScore() != null) {
                context.append(", ATS Score ").append(latest.getAtsScore()).append("/100");
            }
            context.append(")");
            contextUsed.add("Resumes (" + resumes.size() + ")");
        }

        if (!skills.isEmpty()) {
            String skillSummary = skills.stream()
                    .limit(8)
                    .map(s -> s.getName() + " Lvl " + s.getCurrentLevel() + "/" + s.getTargetLevel() + " [" + s.getStatus() + "]")
                    .collect(Collectors.joining("; "));
            context.append("\nTracked Skills: ").append(skillSummary);
            contextUsed.add("Skills (" + skills.size() + ")");
        }

        if (!jobs.isEmpty()) {
            String jobSummary = jobs.stream()
                    .limit(6)
                    .map(j -> j.getRoleTitle() + " @ " + j.getCompany() + " (" + j.getStatus() + ")")
                    .collect(Collectors.joining("; "));
            context.append("\nRecent Job Applications: ").append(jobSummary);
            contextUsed.add("Applications (" + jobs.size() + ")");
        }

        List<AiCareerService.AssistantTurn> history = request.history() == null
                ? List.of()
                : request.history().stream()
                        .map(h -> new AiCareerService.AssistantTurn(h.role(), h.content()))
                        .toList();

        AiCareerService.AiStatus status = aiCareerService.status();
        AiCareerService.AssistantResult result = aiCareerService.chatCareerAssistant(
                context.toString(),
                request.message().trim(),
                request.focusArea(),
                history
        );

        return new AssistantDtos.ChatResponse(
                result.reply(),
                result.suggestedActions(),
                status.provider(),
                status.model(),
                contextUsed
        );
    }
}
