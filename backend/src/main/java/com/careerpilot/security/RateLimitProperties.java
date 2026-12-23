package com.careerpilot.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Single-instance in-memory rate limiting configuration.
 * For multi-replica / distributed deployments, replace RateLimitService with a shared store (e.g. Redis + Bucket4j)
 * or enforce equivalent limits at an upstream API gateway.
 */
@Component
@ConfigurationProperties(prefix = "careerpilot.rate-limit")
public class RateLimitProperties {

    private boolean enabled = true;
    private boolean trustProxyHeaders = false;
    private int loginPerMinute = 10;
    private int registerPerHour = 10;
    private int forgotPasswordPerHour = 5;
    private int resetPasswordPerHour = 10;
    private int assistantPerMinute = 15;
    private int resumeAiPerMinute = 10;
    private int interviewAiPerMinute = 20;
    private int plannerAiPerMinute = 10;
    private int roadmapAiPerMinute = 10;
    private int jobFinderRefreshPerMinute = 3;

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }

    public boolean isTrustProxyHeaders() { return trustProxyHeaders; }
    public void setTrustProxyHeaders(boolean trustProxyHeaders) { this.trustProxyHeaders = trustProxyHeaders; }

    public int getLoginPerMinute() { return loginPerMinute; }
    public void setLoginPerMinute(int loginPerMinute) { this.loginPerMinute = loginPerMinute; }

    public int getRegisterPerHour() { return registerPerHour; }
    public void setRegisterPerHour(int registerPerHour) { this.registerPerHour = registerPerHour; }

    public int getForgotPasswordPerHour() { return forgotPasswordPerHour; }
    public void setForgotPasswordPerHour(int forgotPasswordPerHour) { this.forgotPasswordPerHour = forgotPasswordPerHour; }

    public int getResetPasswordPerHour() { return resetPasswordPerHour; }
    public void setResetPasswordPerHour(int resetPasswordPerHour) { this.resetPasswordPerHour = resetPasswordPerHour; }

    public int getAssistantPerMinute() { return assistantPerMinute; }
    public void setAssistantPerMinute(int assistantPerMinute) { this.assistantPerMinute = assistantPerMinute; }

    public int getResumeAiPerMinute() { return resumeAiPerMinute; }
    public void setResumeAiPerMinute(int resumeAiPerMinute) { this.resumeAiPerMinute = resumeAiPerMinute; }

    public int getInterviewAiPerMinute() { return interviewAiPerMinute; }
    public void setInterviewAiPerMinute(int interviewAiPerMinute) { this.interviewAiPerMinute = interviewAiPerMinute; }

    public int getPlannerAiPerMinute() { return plannerAiPerMinute; }
    public void setPlannerAiPerMinute(int plannerAiPerMinute) { this.plannerAiPerMinute = plannerAiPerMinute; }

    public int getRoadmapAiPerMinute() { return roadmapAiPerMinute; }
    public void setRoadmapAiPerMinute(int roadmapAiPerMinute) { this.roadmapAiPerMinute = roadmapAiPerMinute; }

    public int getJobFinderRefreshPerMinute() { return jobFinderRefreshPerMinute; }
    public void setJobFinderRefreshPerMinute(int jobFinderRefreshPerMinute) { this.jobFinderRefreshPerMinute = jobFinderRefreshPerMinute; }
}
