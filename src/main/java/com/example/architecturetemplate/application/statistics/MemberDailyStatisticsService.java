package com.example.architecturetemplate.application.statistics;

import com.example.architecturetemplate.domain.member.MemberRepository;
import com.example.architecturetemplate.domain.statistics.MemberDailyStatistics;
import com.example.architecturetemplate.domain.statistics.MemberDailyStatisticsRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Core business logic for the daily batch job (AGENTS.md section 3):
 * aggregates how many members were newly created on a given date.
 * Idempotent — re-running for a date that was already aggregated returns the
 * stored result instead of counting again, so the batch step can be retried
 * safely without producing duplicate rows.
 *
 * AGENTS.md section 3 runs this batch from the WAS subnet rather than a
 * dedicated batch server, so a run can in principle be triggered from either
 * of the 2 WAS instances for the same date. If both race past the
 * findByStatDate check before either saves, the loser's insert fails the
 * unique constraint on stat_date (see V2__create_member_daily_statistics.sql);
 * that is handled the same way as the member-login race in
 * MemberLoginService — re-read instead of letting the exception surface.
 */
@Service
public class MemberDailyStatisticsService {

    private final MemberRepository memberRepository;
    private final MemberDailyStatisticsRepository statisticsRepository;
    private final Clock clock;

    public MemberDailyStatisticsService(
            MemberRepository memberRepository,
            MemberDailyStatisticsRepository statisticsRepository,
            Clock clock
    ) {
        this.memberRepository = memberRepository;
        this.statisticsRepository = statisticsRepository;
        this.clock = clock;
    }

    public MemberDailyStatistics aggregate(LocalDate statDate) {
        return statisticsRepository.findByStatDate(statDate)
                .orElseGet(() -> aggregateAndSave(statDate));
    }

    private MemberDailyStatistics aggregateAndSave(LocalDate statDate) {
        long newMemberCount = memberRepository.countCreatedOn(statDate);
        try {
            return statisticsRepository.save(
                    MemberDailyStatistics.of(statDate, newMemberCount, Instant.now(clock))
            );
        } catch (DataIntegrityViolationException concurrentAggregation) {
            return statisticsRepository.findByStatDate(statDate)
                    .orElseThrow(() -> concurrentAggregation);
        }
    }
}
