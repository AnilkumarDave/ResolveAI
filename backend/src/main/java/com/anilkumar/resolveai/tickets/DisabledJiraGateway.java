package com.anilkumar.resolveai.tickets;

import org.springframework.stereotype.Component;

@Component
public class DisabledJiraGateway implements JiraGateway {
    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public String create(String approvedCanonicalPayload) {
        throw new IllegalStateException("Jira integration is disabled");
    }
}
