package com.example.architecturetemplate.infrastructure.batch;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobParameters;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.JobParametersInvalidException;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.repository.JobInstanceAlreadyCompleteException;
import org.springframework.batch.core.repository.JobRestartException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Actually triggers {@code memberDailyStatisticsJob} every day. Without this,
 * the Job/Step beans in {@link MemberDailyStatisticsJobConfig} are defined
 * but nothing ever calls JobLauncher#run — the batch would never execute in
 * production even though spring.batch.job.enabled=false only disables the
 * auto-run-at-startup launcher, not this scheduled trigger.
 *
 * Both WAS instances run this same cron. Spring Batch's JobRepository
 * metadata uniqueness (one JobInstance per Job name + JobParameters) acts as
 * an implicit distributed lock: whichever node loses the race gets
 * JobInstanceAlreadyCompleteException or JobExecutionAlreadyRunningException
 * and treats that as "the other node already handled it" — the same
 * catch-and-recover shape already used for DB unique-constraint races
 * elsewhere in this codebase (MemberLoginService).
 */
@Component
public class MemberDailyStatisticsScheduler {

    private static final Logger log = LoggerFactory.getLogger(MemberDailyStatisticsScheduler.class);

    private final JobLauncher jobLauncher;
    private final Job memberDailyStatisticsJob;
    private final Clock clock;

    public MemberDailyStatisticsScheduler(JobLauncher jobLauncher, Job memberDailyStatisticsJob, Clock clock) {
        this.jobLauncher = jobLauncher;
        this.memberDailyStatisticsJob = memberDailyStatisticsJob;
        this.clock = clock;
    }

    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Seoul")
    public void runDailyStatisticsJob() throws JobParametersInvalidException, JobRestartException {
        LocalDate targetDate = LocalDate.now(clock).minusDays(1);
        JobParameters jobParameters = new JobParametersBuilder()
                .addString("targetDate", targetDate.toString())
                .toJobParameters();
        try {
            jobLauncher.run(memberDailyStatisticsJob, jobParameters);
        } catch (JobInstanceAlreadyCompleteException | JobExecutionAlreadyRunningException e) {
            log.info("memberDailyStatisticsJob for {} already handled by another WAS node: {}",
                    targetDate, e.getMessage());
        }
    }
}
