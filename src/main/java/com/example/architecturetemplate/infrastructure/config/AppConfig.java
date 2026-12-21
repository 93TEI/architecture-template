package com.example.architecturetemplate.infrastructure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;
import java.time.ZoneId;

@Configuration
@EnableScheduling
public class AppConfig {

    /**
     * Zoned to Asia/Seoul, not UTC — this is the single clock every
     * "what calendar day is this" decision in the app goes through
     * (MemberDailyStatisticsScheduler's "yesterday" calculation,
     * MemberMapperRepositoryAdapter's registered_date bucketing). A plain
     * UTC clock combined with the scheduler's Asia/Seoul cron produced a
     * real bug: at the cron's Seoul-midnight firing time, UTC is still the
     * previous calendar day, so LocalDate.now(utcClock).minusDays(1)
     * landed on the day BEFORE the one actually intended. Instant.now(clock)
     * call sites elsewhere (MemberLoginService, MemberDailyStatisticsService)
     * are unaffected by this zone — Clock#instant() always returns the same
     * UTC instant regardless of the Clock's zone; only LocalDate
     * derivation depends on it.
     */
    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("Asia/Seoul"));
    }
}
