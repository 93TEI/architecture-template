package com.example.architecturetemplate.infrastructure.batch;

import org.junit.jupiter.api.Test;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParametersInvalidException;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.repository.JobInstanceAlreadyCompleteException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class MemberDailyStatisticsSchedulerTest {

    private final Job job = mock(Job.class);
    private final JobLauncher jobLauncher = mock(JobLauncher.class);

    // 2026-12-19T00:05:00+09:00 (Asia/Seoul) == 2026-12-18T15:05:00Z — the
    // instant the cron actually fires at, expressed the same way
    // production's Clock bean (AppConfig, zoned to Asia/Seoul) sees it.
    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-12-18T15:05:00Z"), ZoneId.of("Asia/Seoul"));

    @Test
    void 매일_정해진_시각에_어제_날짜를_파라미터로_배치를_실행한다() throws Exception {
        MemberDailyStatisticsScheduler scheduler =
                new MemberDailyStatisticsScheduler(jobLauncher, job, fixedClock);

        scheduler.runDailyStatisticsJob();

        // Hardcoded, not derived from fixedClock again: the cron fires at
        // Seoul midnight on 12-19, so "yesterday" must be 12-18 — a UTC
        // clock would have wrongly computed 12-17 here (the bug this test
        // is meant to catch; see AppConfig's Javadoc).
        LocalDate expectedTargetDate = LocalDate.of(2026, 12, 18);
        verify(jobLauncher, times(1)).run(eq(job), any());
        verify(jobLauncher).run(eq(job), argThatTargetDateEquals(expectedTargetDate));
    }

    @Test
    void 다른_WAS_인스턴스가_이미_같은_날짜_배치를_실행완료했으면_예외를_삼키고_정상_종료한다() throws Exception {
        given(jobLauncher.run(eq(job), any()))
                .willThrow(new JobInstanceAlreadyCompleteException("already completed by another node"));
        MemberDailyStatisticsScheduler scheduler =
                new MemberDailyStatisticsScheduler(jobLauncher, job, fixedClock);

        assertThatCode(scheduler::runDailyStatisticsJob).doesNotThrowAnyException();
    }

    @Test
    void 다른_WAS_인스턴스가_같은_순간_같은_배치를_실행중이면_예외를_삼키고_정상_종료한다() throws Exception {
        given(jobLauncher.run(eq(job), any()))
                .willThrow(new JobExecutionAlreadyRunningException("already running on another node"));
        MemberDailyStatisticsScheduler scheduler =
                new MemberDailyStatisticsScheduler(jobLauncher, job, fixedClock);

        assertThatCode(scheduler::runDailyStatisticsJob).doesNotThrowAnyException();
    }

    @Test
    void 그외_배치_실행_예외는_그대로_전파한다() throws Exception {
        given(jobLauncher.run(eq(job), any()))
                .willThrow(new JobParametersInvalidException("bad params"));
        MemberDailyStatisticsScheduler scheduler =
                new MemberDailyStatisticsScheduler(jobLauncher, job, fixedClock);

        assertThatCode(scheduler::runDailyStatisticsJob)
                .isInstanceOf(JobParametersInvalidException.class);
    }

    private org.springframework.batch.core.JobParameters argThatTargetDateEquals(LocalDate expected) {
        return org.mockito.ArgumentMatchers.argThat(params ->
                params != null && expected.toString().equals(params.getString("targetDate")));
    }
}
