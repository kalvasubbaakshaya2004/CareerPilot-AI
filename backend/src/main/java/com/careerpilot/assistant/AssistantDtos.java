package com.careerpilot.assistant;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class AssistantDtos {

    private AssistantDtos() {
    }

    public record HistoryMessage(
            @Size(max = 20)
            String role,

            @Size(max = 2000)
            String content
    ) {}

    public record ChatRequest(
            @NotBlank(message = "Message is required")
            @Size(max = 2000, message = "Message must be at most 2000 characters")
            String message,

            @Size(max = 60)
            String focusArea,

            @Size(max = 12)
            List<HistoryMessage> history
    ) {}

    public record ChatResponse(
            String reply,
            List<String> suggestedActions,
            String provider,
            String model,
            List<String> contextUsed
    ) {}
}
