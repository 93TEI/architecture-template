package com.example.architecturetemplate.infrastructure.statistics;

import java.time.Instant;
import java.time.LocalDate;

public class MemberDailyStatisticsRow {

    private Long id;
    private LocalDate statDate;
    private long newMemberCount;
    private Instant createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public LocalDate getStatDate() {
        return statDate;
    }

    public void setStatDate(LocalDate statDate) {
        this.statDate = statDate;
    }

    public long getNewMemberCount() {
        return newMemberCount;
    }

    public void setNewMemberCount(long newMemberCount) {
        this.newMemberCount = newMemberCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
