package com.example.architecturetemplate.domain.member;

import java.time.Instant;

public record Member(
        Long id,
        String keycloakSub,
        String email,
        String name,
        Instant createdAt
) {

    public static Member newMember(String keycloakSub, String email, String name, Instant createdAt) {
        if (keycloakSub == null || keycloakSub.isBlank()) {
            throw new IllegalArgumentException("keycloakSub must not be blank");
        }
        return new Member(null, keycloakSub, email, name, createdAt);
    }

    public Member withId(Long id) {
        return new Member(id, keycloakSub, email, name, createdAt);
    }
}
