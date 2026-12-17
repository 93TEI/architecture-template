package com.example.architecturetemplate.infrastructure.member;

import java.time.Instant;

/**
 * Mutable persistence-row DTO for MyBatis result mapping only.
 * Kept out of the domain layer so the domain {@code Member} record stays
 * framework-free; converted to/from it in {@link MemberMapperRepositoryAdapter}.
 */
public class MemberRow {

    private Long id;
    private String keycloakSub;
    private String email;
    private String name;
    private Instant createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getKeycloakSub() {
        return keycloakSub;
    }

    public void setKeycloakSub(String keycloakSub) {
        this.keycloakSub = keycloakSub;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
