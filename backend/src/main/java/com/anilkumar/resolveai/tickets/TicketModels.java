package com.anilkumar.resolveai.tickets;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import com.anilkumar.resolveai.analysis.IncidentAnalysis;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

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

    @JsonDeserialize(using = DecisionRequestDeserializer.class)
    public record DecisionRequest(@NotNull @Positive Long version, @NotNull Decision decision) {}

    public static final class DecisionRequestDeserializer extends ValueDeserializer<DecisionRequest> {
        @Override
        public DecisionRequest deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.currentToken() != JsonToken.START_OBJECT) {
                return context.reportInputMismatch(DecisionRequest.class, "Invalid approval request");
            }
            Long version = null;
            Decision decision = null;
            boolean seenVersion = false;
            boolean seenDecision = false;
            while (parser.nextToken() != JsonToken.END_OBJECT) {
                if (parser.currentToken() != JsonToken.PROPERTY_NAME) {
                    return context.reportInputMismatch(DecisionRequest.class, "Invalid approval request");
                }
                String name = parser.currentName();
                JsonToken value = parser.nextToken();
                if ("version".equals(name) && !seenVersion && value == JsonToken.VALUE_NUMBER_INT) {
                    seenVersion = true;
                    version = parser.getLongValue();
                } else if ("decision".equals(name) && !seenDecision && value == JsonToken.VALUE_STRING) {
                    seenDecision = true;
                    String text = parser.getString();
                    if ("APPROVED".equals(text)) {
                        decision = Decision.APPROVED;
                    } else if ("REJECTED".equals(text)) {
                        decision = Decision.REJECTED;
                    } else {
                        return context.reportInputMismatch(DecisionRequest.class, "Invalid approval request");
                    }
                } else {
                    return context.reportInputMismatch(DecisionRequest.class, "Invalid approval request");
                }
            }
            if (!seenVersion || !seenDecision) {
                return context.reportInputMismatch(DecisionRequest.class, "Invalid approval request");
            }
            return new DecisionRequest(version, decision);
        }
    }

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
