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

import java.time.Clock;
import java.time.LocalDate;

/**
 * Daily batch job (AGENTS.md section 3): aggregates yesterday's new-member
 * count. Business logic itself lives in MemberDailyStatisticsService; this
 * class only wires it into a Spring Batch Job/Step.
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
            MemberDailyStatisticsService memberDailyStatisticsService,
            Clock clock
    ) {
        return new StepBuilder("memberDailyStatisticsStep", jobRepository)
                .tasklet((contribution, chunkContext) -> {
                    LocalDate yesterday = LocalDate.now(clock).minusDays(1);
                    memberDailyStatisticsService.aggregate(yesterday);
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                .build();
    }
}
