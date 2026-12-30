package com.anilkumar.resolveai.tickets;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import com.anilkumar.resolveai.analysis.AiServiceException;
import com.anilkumar.resolveai.analysis.IncidentAnalysis;
import com.anilkumar.resolveai.analysis.IncidentAnalysisClient;
import com.anilkumar.resolveai.tickets.TicketModels.Creation;
import com.anilkumar.resolveai.tickets.TicketModels.Decision;
import com.anilkumar.resolveai.tickets.TicketModels.EditRequest;
import com.anilkumar.resolveai.tickets.TicketModels.Preview;
import com.anilkumar.resolveai.tickets.TicketModels.TicketPayload;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

@Service
public class TicketWorkflowService {
    private final JdbcTemplate db;
    private final TransactionTemplate transactions;
    private final ObjectMapper json;
    private final IncidentAnalysisClient ai;
    private final JiraGateway jira;
    private final String project;
    private final String issueType;
    private final Map<String, String> priorities;
    private final Set<String> allowedPriorities;

    public TicketWorkflowService(
            JdbcTemplate db, TransactionTemplate transactions, ObjectMapper json,
            IncidentAnalysisClient ai, JiraGateway jira,
            @Value("${resolveai.ticket.project-key}") String project,
            @Value("${resolveai.ticket.issue-type}") String issueType,
            @Value("${resolveai.ticket.priority-low}") String low,
            @Value("${resolveai.ticket.priority-medium}") String medium,
            @Value("${resolveai.ticket.priority-high}") String high,
            @Value("${resolveai.ticket.priority-critical}") String critical
    ) {
        if (List.of(project, issueType, low, medium, high, critical).stream().anyMatch(String::isBlank)) {
            throw new IllegalStateException("Ticket mapping must be configured");
        }
        this.db = db;
        this.transactions = transactions;
        this.json = json;
        this.ai = ai;
        this.jira = jira;
        this.project = project;
        this.issueType = issueType;
        this.priorities = Map.of("Low", low, "Medium", medium, "High", high, "Critical", critical);
        this.allowedPriorities = Set.copyOf(priorities.values());
    }

    public IncidentAnalysis analyse(String description) {
        return ai.analyse(description);
    }

    public Preview createPreview(String actor, String description) {
        IncidentAnalysis analysis = ai.analyse(description);
        String details = "Incident:\n" + description + "\n\nAnalysis:\n" + analysis.summary()
                + "\n\nCategory: " + analysis.category()
                + "\nSeverity: " + analysis.severity()
                + "\nEscalation required: " + analysis.escalationRequired()
                + "\n\nTroubleshooting:\n" + String.join("\n", analysis.troubleshootingSteps())
                + "\n\nSource document IDs: " + String.join(", ", analysis.sourceDocumentIds());
        if (analysis.summary().isBlank() || analysis.summary().length() > 255 || details.length() > 16000) {
            throw new AiServiceException();
        }
        UUID id = UUID.randomUUID();
        var payload = new TicketPayload(project, issueType, analysis.summary(), details,
                priorities.get(analysis.severity()), UUID.randomUUID().toString());
        String canonical = json.writeValueAsString(payload);
        String analysisJson = json.writeValueAsString(analysis);
        return Objects.requireNonNull(transactions.execute(status -> {
            db.update("INSERT INTO ticket_previews (preview_id, owner_subject, status, current_version) "
                    + "VALUES (?, ?, 'DRAFT', 1)", id, actor);
            insertVersion(id, 1, actor, canonical, analysisJson);
            audit(id, actor, "PREVIEW_CREATED", 1);
            return new Preview(id, 1, "DRAFT", payload, analysis);
        }));
    }

    public Preview getPreview(UUID id, String actor) {
        return findPreview(id, actor, false);
    }

    public Preview edit(UUID id, String actor, EditRequest edit) {
        return Objects.requireNonNull(transactions.execute(status -> {
            Preview current = findPreview(id, actor, true);
            requireVersion(current, edit.version());
            requireEditable(current);
            if (!allowedPriorities.contains(edit.priority())) {
                throw new WorkflowException(HttpStatus.BAD_REQUEST, "Invalid priority");
            }
            TicketPayload previous = current.ticket();
            TicketPayload updated = new TicketPayload(previous.projectKey(), previous.issueType(),
                    edit.summary(), edit.description(), edit.priority(), previous.correlationId());
            long version = current.version() + 1;
            insertVersion(id, version, actor, json.writeValueAsString(updated),
                    json.writeValueAsString(current.analysis()));
            db.update("UPDATE ticket_previews SET current_version = ?, status = 'DRAFT', "
                    + "updated_at = CURRENT_TIMESTAMP WHERE preview_id = ?", version, id);
            audit(id, actor, "PREVIEW_EDITED", version);
            return new Preview(id, version, "DRAFT", updated, current.analysis());
        }));
    }

    public Preview decide(UUID id, String actor, long version, Decision decision) {
        return Objects.requireNonNull(transactions.execute(status -> {
            Preview current = findPreview(id, actor, true);
            requireVersion(current, version);
            requireEditable(current);
            String digest = versionDigest(id, version);
            db.update("INSERT INTO ticket_approvals "
                    + "(approval_id, preview_id, preview_version, payload_sha256, actor_subject, decision) "
                    + "VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(), id, version, digest, actor, decision.name());
            db.update("UPDATE ticket_previews SET status = ?, updated_at = CURRENT_TIMESTAMP "
                    + "WHERE preview_id = ?", decision.name(), id);
            audit(id, actor, decision.name(), version);
            return new Preview(id, version, decision.name(), current.ticket(), current.analysis());
        }));
    }

    public Creation create(UUID id, String actor, long version, String idempotencyKey) {
        if (idempotencyKey == null || !idempotencyKey.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw new WorkflowException(HttpStatus.BAD_REQUEST, "Invalid idempotency key");
        }
        Claim claim;
        try {
            claim = Objects.requireNonNull(transactions.execute(status -> claim(id, actor, version, idempotencyKey)));
        } catch (DataIntegrityViolationException ex) {
            throw new WorkflowException(HttpStatus.CONFLICT, "Idempotency key is already in use");
        }
        if (claim.payload() == null) {
            return claim.creation();
        }
        String key;
        try {
            key = jira.create(claim.payload());
        } catch (RuntimeException ex) {
            return complete(id, actor, version, claim.creation().operationId(), null);
        }
        if (key == null || !key.matches("[A-Z][A-Z0-9_]*-[0-9]+")) {
            return complete(id, actor, version, claim.creation().operationId(), null);
        }
        return complete(id, actor, version, claim.creation().operationId(), key);
    }

    private Claim claim(UUID id, String actor, long version, String idempotencyKey) {
        Preview preview = findPreview(id, actor, true);
        List<Operation> operations = db.query(
                "SELECT operation_id, idempotency_key, actor_subject, preview_version, status, jira_issue_key "
                        + "FROM ticket_creation_operations WHERE preview_id = ?",
                (rs, row) -> new Operation(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3),
                        rs.getLong(4), rs.getString(5), rs.getString(6)), id);
        if (!operations.isEmpty()) {
            Operation operation = operations.getFirst();
            if (!operation.actor().equals(actor) || !operation.key().equals(idempotencyKey)
                    || operation.version() != version) {
                throw new WorkflowException(HttpStatus.CONFLICT, "Creation already requested");
            }
            return new Claim(new Creation(operation.id(), operation.status(), operation.issueKey()), null);
        }
        requireVersion(preview, version);
        if (!preview.status().equals("APPROVED")) {
            throw new WorkflowException(HttpStatus.CONFLICT, "Current preview requires approval");
        }
        String canonical = db.queryForObject(
                "SELECT ticket_payload FROM ticket_preview_versions WHERE preview_id = ? AND version = ?",
                String.class, id, version);
        String digest = hash(Objects.requireNonNull(canonical));
        Integer count = db.queryForObject(
                "SELECT COUNT(*) FROM ticket_approvals WHERE preview_id = ? AND preview_version = ? "
                        + "AND actor_subject = ? AND decision = 'APPROVED' AND payload_sha256 = ?",
                Integer.class, id, version, actor, digest);
        if (count == null || count == 0) {
            throw new WorkflowException(HttpStatus.CONFLICT, "Current preview requires approval");
        }
        if (!jira.isAvailable()) {
            throw new WorkflowException(HttpStatus.SERVICE_UNAVAILABLE, "Jira creation is disabled");
        }
        UUID operation = UUID.randomUUID();
        db.update("INSERT INTO ticket_creation_operations (operation_id, preview_id, idempotency_key, "
                        + "actor_subject, preview_version, payload_sha256, status) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 'CREATING')",
                operation, id, idempotencyKey, actor, version, digest);
        db.update("UPDATE ticket_previews SET status = 'CREATING', updated_at = CURRENT_TIMESTAMP "
                + "WHERE preview_id = ?", id);
        audit(id, actor, "CREATION_CLAIMED", version);
        return new Claim(new Creation(operation, "CREATING", null), canonical);
    }

    private Creation complete(UUID id, String actor, long version, UUID operation, String key) {
        return Objects.requireNonNull(transactions.execute(status -> {
            String result = key == null ? "UNKNOWN" : "CREATED";
            db.update("UPDATE ticket_creation_operations SET status = ?, jira_issue_key = ?, "
                    + "updated_at = CURRENT_TIMESTAMP WHERE operation_id = ? AND status = 'CREATING'",
                    result, key, operation);
            db.update("UPDATE ticket_previews SET status = ?, updated_at = CURRENT_TIMESTAMP "
                    + "WHERE preview_id = ? AND status = 'CREATING'", result, id);
            audit(id, actor, "CREATION_" + result, version);
            return new Creation(operation, result, key);
        }));
    }

    private Preview findPreview(UUID id, String actor, boolean lock) {
        String sql = "SELECT p.current_version, p.status, v.ticket_payload, v.analysis::text "
                + "FROM ticket_previews p JOIN ticket_preview_versions v "
                + "ON v.preview_id = p.preview_id AND v.version = p.current_version "
                + "WHERE p.preview_id = ? AND p.owner_subject = ?" + (lock ? " FOR UPDATE OF p" : "");
        List<Preview> previews = db.query(sql, (rs, row) -> new Preview(id, rs.getLong(1), rs.getString(2),
                json.readValue(rs.getString(3), TicketPayload.class),
                json.readValue(rs.getString(4), IncidentAnalysis.class)), id, actor);
        if (previews.isEmpty()) {
            throw new WorkflowException(HttpStatus.NOT_FOUND, "Preview not found");
        }
        return previews.getFirst();
    }

    private void insertVersion(UUID id, long version, String actor, String canonical, String analysisJson) {
        db.update("INSERT INTO ticket_preview_versions "
                        + "(preview_id, version, ticket_payload, analysis, payload_sha256, created_by) "
                        + "VALUES (?, ?, ?, ?::jsonb, ?, ?)",
                id, version, canonical, analysisJson, hash(canonical), actor);
    }

    private String versionDigest(UUID id, long version) {
        return db.queryForObject("SELECT payload_sha256 FROM ticket_preview_versions "
                + "WHERE preview_id = ? AND version = ?", String.class, id, version);
    }

    private void audit(UUID id, String actor, String action, long version) {
        db.update("INSERT INTO ticket_workflow_audit "
                + "(audit_id, preview_id, actor_subject, action, preview_version) VALUES (?, ?, ?, ?, ?)",
                UUID.randomUUID(), id, actor, action, version);
    }

    private static void requireVersion(Preview preview, long version) {
        if (preview.version() != version) {
            throw new WorkflowException(HttpStatus.CONFLICT, "Preview version is stale");
        }
    }

    private static void requireEditable(Preview preview) {
        if (!Set.of("DRAFT", "APPROVED", "REJECTED").contains(preview.status())) {
            throw new WorkflowException(HttpStatus.CONFLICT, "Preview cannot be changed");
        }
    }

    private static String hash(String payload) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable", ex);
        }
    }

    private record Operation(UUID id, String key, String actor, long version, String status, String issueKey) {}
    private record Claim(Creation creation, String payload) {}
}
