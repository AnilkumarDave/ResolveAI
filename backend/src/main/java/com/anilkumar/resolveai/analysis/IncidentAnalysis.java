package com.anilkumar.resolveai.analysis;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record IncidentAnalysis(
        @NotNull @Pattern(regexp = "Network|Hardware|Software|Access|Cybersecurity|Other")
        String category,
        @NotNull @Pattern(regexp = "Low|Medium|High|Critical")
        String severity,
        @NotNull String summary,
        @JsonProperty("troubleshooting_steps")
        @NotNull List<@NotNull String> troubleshootingSteps,
        @JsonProperty("escalation_required")
        @NotNull Boolean escalationRequired,
        @JsonProperty("source_document_ids")
        @NotNull List<@NotNull String> sourceDocumentIds
) {
    public record Response(
            @NotNull String description,
            @NotNull @Valid IncidentAnalysis analysis
    ) {}
}
