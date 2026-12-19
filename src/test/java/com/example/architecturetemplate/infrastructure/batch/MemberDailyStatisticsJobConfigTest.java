package com.example.architecturetemplate.infrastructure.batch;

import com.example.architecturetemplate.domain.member.Member;
import com.example.architecturetemplate.domain.member.MemberRepository;
import com.example.architecturetemplate.domain.statistics.MemberDailyStatisticsRepository;
import com.example.architecturetemplate.testsupport.BatchJobTestApplication;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.Job;
import org.springframework.batch.core.JobExecution;
import org.springframework.batch.core.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.MariaDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.batch.core.BatchStatus.COMPLETED;

/**
 * Runs the real Job through a real JobLauncher/JobRepository against a real
 * database — not MemberDailyStatisticsService called directly — so it
 * actually exercises how MemberDailyStatisticsJobConfig wires the
 * "targetDate" JobParameter into the step. A step that silently ignored
 * that parameter and recomputed "yesterday" itself (the bug this test
 * caught; see MemberDailyStatisticsJobConfig's Javadoc) would still pass
 * any test that calls MemberDailyStatisticsService.aggregate(...) directly,
 * since that class was never the broken part.
 */
@Testcontainers
@SpringBootTest(classes = BatchJobTestApplication.class)
class MemberDailyStatisticsJobConfigTest {

    @Container
    @ServiceConnection
    static final MariaDBContainer<?> MARIADB = new MariaDBContainer<>("mariadb:11.4");

    private final JobLauncher jobLauncher;
    private final Job memberDailyStatisticsJob;
    private final MemberRepository memberRepository;
    private final MemberDailyStatisticsRepository statisticsRepository;

    @Autowired
    MemberDailyStatisticsJobConfigTest(
            JobLauncher jobLauncher,
            Job memberDailyStatisticsJob,
            MemberRepository memberRepository,
            MemberDailyStatisticsRepository statisticsRepository
    ) {
        this.jobLauncher = jobLauncher;
        this.memberDailyStatisticsJob = memberDailyStatisticsJob;
        this.memberRepository = memberRepository;
        this.statisticsRepository = statisticsRepository;
    }

    @Test
    void targetDate_파라미터로_전달한_날짜를_실제로_집계한다() throws Exception {
        LocalDate targetDate = LocalDate.of(2020, 3, 15);
        LocalDate otherDate = targetDate.plusDays(1);
        memberRepository.save(Member.newMember("job-test-sub-1", "a@example.com", "A",
                targetDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant()));
        memberRepository.save(Member.newMember("job-test-sub-2", "b@example.com", "B",
                otherDate.atStartOfDay(java.time.ZoneOffset.UTC).toInstant()));

        JobExecution execution = jobLauncher.run(memberDailyStatisticsJob,
                new JobParametersBuilder()
                        .addString("targetDate", targetDate.toString())
                        .addLong("uniquifier", System.nanoTime())
                        .toJobParameters());

        assertThat(execution.getStatus()).isEqualTo(COMPLETED);
        Optional<com.example.architecturetemplate.domain.statistics.MemberDailyStatistics> result =
                statisticsRepository.findByStatDate(targetDate);
        assertThat(result).isPresent();
        // Only job-test-sub-1 was registered on targetDate; if the step had
        // ignored the parameter and recomputed "yesterday" from the real
        // clock instead, this row wouldn't exist at all (findByStatDate
        // would be empty) or would count the wrong members.
        assertThat(result.get().newMemberCount()).isEqualTo(1L);
    }
}
