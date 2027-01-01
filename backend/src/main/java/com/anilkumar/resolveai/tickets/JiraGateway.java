package com.anilkumar.resolveai.tickets;

public interface JiraGateway {
    boolean isAvailable();

    String create(String approvedCanonicalPayload);
}
