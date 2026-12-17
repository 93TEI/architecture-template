package com.example.architecturetemplate.domain.statistics;

import java.time.Instant;
import java.time.LocalDate;

public record MemberDailyStatistics(
        Long id,
        LocalDate statDate,
        long newMemberCount,
        Instant createdAt
) {

    public static MemberDailyStatistics of(LocalDate statDate, long newMemberCount, Instant createdAt) {
        if (newMemberCount < 0) {
            throw new IllegalArgumentException("newMemberCount must not be negative");
        }
        return new MemberDailyStatistics(null, statDate, newMemberCount, createdAt);
    }
}
