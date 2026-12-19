package com.example.architecturetemplate.infrastructure.batch;

import com.example.architecturetemplate.application.statistics.MemberDailyStatisticsService;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.repeat.RepeatStatus;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.LocalDate;

/**
 * Daily batch job (AGENTS.md section 3): aggregates yesterday's new-member
 * count. Business logic itself lives in MemberDailyStatisticsService; this
 * class only wires it into a Spring Batch Job/Step.
 *
 * The step reads the "targetDate" job parameter rather than recomputing
 * "yesterday" itself — MemberDailyStatisticsScheduler already computes that
 * date once and puts it in JobParameters specifically so the step runs
 * against the date the caller asked for (needed for both the normal cron
 * path and any future manual backfill-a-missed-day run). Recomputing it
 * independently inside the step, as this used to do, made that parameter
 * dead: a manually-triggered run with an explicit targetDate would silently
 * ignore it and aggregate "yesterday relative to right now" instead — a gap
 * invisible to any mock-based test, since nothing exercised the job through
 * a real JobLauncher with real parameters end-to-end.
 */
@Configuration
public class MemberDailyStatisticsJobConfig {

    @Bean
    public Job memberDailyStatisticsJob(
            JobRepository jobRepository,
            Step memberDailyStatisticsStep
    ) {
        return new JobBuilder("memberDailyStatisticsJob", jobRepository)
                .start(memberDailyStatisticsStep)
                .build();
    }

    @Bean
    public Step memberDailyStatisticsStep(
            JobRepository jobRepository,
            PlatformTransactionManager transactionManager,
            MemberDailyStatisticsService memberDailyStatisticsService
    ) {
        return new StepBuilder("memberDailyStatisticsStep", jobRepository)
                .tasklet((contribution, chunkContext) -> {
                    String targetDateParam = chunkContext.getStepContext()
                            .getStepExecution().getJobParameters().getString("targetDate");
                    LocalDate targetDate = LocalDate.parse(targetDateParam);
                    memberDailyStatisticsService.aggregate(targetDate);
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                .build();
    }
}
