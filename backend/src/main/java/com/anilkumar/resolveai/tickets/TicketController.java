package com.anilkumar.resolveai.tickets;

import java.security.Principal;
import java.util.UUID;

import com.anilkumar.resolveai.analysis.IncidentAnalysis;
import com.anilkumar.resolveai.tickets.TicketModels.CreateRequest;
import com.anilkumar.resolveai.tickets.TicketModels.Creation;
import com.anilkumar.resolveai.tickets.TicketModels.DecisionRequest;
import com.anilkumar.resolveai.tickets.TicketModels.EditRequest;
import com.anilkumar.resolveai.tickets.TicketModels.IncidentRequest;
import com.anilkumar.resolveai.tickets.TicketModels.Preview;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class TicketController {
    private final TicketWorkflowService workflow;

    public TicketController(TicketWorkflowService workflow) {
        this.workflow = workflow;
    }

    @PostMapping("/incidents/analyse")
    public IncidentAnalysis analyse(@Valid @RequestBody IncidentRequest request) {
        return workflow.analyse(request.description());
    }

    @PostMapping("/ticket-previews")
    @ResponseStatus(HttpStatus.CREATED)
    public Preview createPreview(@Valid @RequestBody IncidentRequest request, Principal principal) {
        return workflow.createPreview(principal.getName(), request.description());
    }

    @GetMapping("/ticket-previews/{id}")
    public Preview getPreview(@PathVariable UUID id, Principal principal) {
        return workflow.getPreview(id, principal.getName());
    }

    @PutMapping("/ticket-previews/{id}")
    public Preview edit(@PathVariable UUID id, @Valid @RequestBody EditRequest request, Principal principal) {
        return workflow.edit(id, principal.getName(), request);
    }

    @PostMapping("/ticket-previews/{id}/approval")
    public Preview decide(@PathVariable UUID id, @Valid @RequestBody DecisionRequest request, Principal principal) {
        return workflow.decide(id, principal.getName(), request.version(), request.decision());
    }

    @PostMapping("/ticket-previews/{id}/create")
    public Creation create(
            @PathVariable UUID id, @Valid @RequestBody CreateRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey, Principal principal
    ) {
        return workflow.create(id, principal.getName(), request.version(), idempotencyKey);
    }
}
