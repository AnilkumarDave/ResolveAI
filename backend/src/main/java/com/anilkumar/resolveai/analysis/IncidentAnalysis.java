package com.anilkumar.resolveai.analysis;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record IncidentAnalysis(
        @NotNull @Pattern(regexp = "Network|Hardware|Software|Access|Cybersecurity|Other")
        String category,
        @NotNull @Pattern(regexp = "Low|Medium|High|Critical")
        String severity,
        @NotNull @Size(max = 4000) String summary,
        @JsonProperty("troubleshooting_steps")
        @NotNull @Size(max = 50) List<@NotNull @Size(max = 2000) String> troubleshootingSteps,
        @JsonProperty("escalation_required")
        @NotNull Boolean escalationRequired,
        @JsonProperty("source_document_ids")
        @NotNull @Size(max = 50) List<@NotNull @Size(max = 256) String> sourceDocumentIds
) {
    public record Response(
            @NotNull @Size(max = 2000) String description,
            @NotNull @Valid IncidentAnalysis analysis
    ) {}
}
