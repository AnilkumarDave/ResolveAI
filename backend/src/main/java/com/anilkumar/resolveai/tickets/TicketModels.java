package com.anilkumar.resolveai.tickets;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import com.anilkumar.resolveai.analysis.IncidentAnalysis;

public final class TicketModels {
    private TicketModels() {}

    public record IncidentRequest(@NotBlank @Size(min = 5, max = 2000) String description) {}

    public record EditRequest(
            @NotNull Long version,
            @NotBlank @Size(max = 255) String summary,
            @NotBlank @Size(max = 16000) String description,
            @NotBlank @Size(max = 100) String priority
    ) {}

    public enum Decision { APPROVED, REJECTED }

    public record DecisionRequest(@NotNull Long version, @NotNull Decision decision) {}

    public record CreateRequest(@NotNull Long version) {}

    public record TicketPayload(
            String projectKey,
            String issueType,
            String summary,
            String description,
            String priority,
            String correlationId
    ) {}

    public record Preview(
            UUID id,
            long version,
            String status,
            TicketPayload ticket,
            IncidentAnalysis analysis
    ) {}

    public record Creation(UUID operationId, String status, String issueKey) {}
}
