package com.example.architecturetemplate.testsupport;

import com.example.architecturetemplate.application.statistics.MemberDailyStatisticsService;
import com.example.architecturetemplate.infrastructure.batch.MemberDailyStatisticsJobConfig;
import com.example.architecturetemplate.infrastructure.member.MemberMapperRepositoryAdapter;
import com.example.architecturetemplate.infrastructure.statistics.MemberDailyStatisticsMapperRepositoryAdapter;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.oauth2.client.servlet.OAuth2ClientAutoConfiguration;
import org.springframework.context.annotation.Bean;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Minimal Spring Boot context to run MemberDailyStatisticsJobConfig's real
 * Job through a real JobLauncher against a real database — unlike
 * MapperTestApplication, this does NOT exclude BatchAutoConfiguration,
 * since the whole point is to exercise Spring Batch's own JobRepository
 * machinery (job parameter handling, JobInstance uniqueness) rather than
 * calling MemberDailyStatisticsService directly. OAuth2ClientAutoConfiguration
 * is still excluded for the same reason as MapperTestApplication: no
 * SecurityConfig is scanned here to consume a ClientRegistrationRepository.
 */
@SpringBootApplication(
        exclude = OAuth2ClientAutoConfiguration.class,
        scanBasePackageClasses = {
                MemberMapperRepositoryAdapter.class,
                MemberDailyStatisticsMapperRepositoryAdapter.class,
                MemberDailyStatisticsService.class,
                MemberDailyStatisticsJobConfig.class
        }
)
@MapperScan(basePackageClasses = {
        MemberMapperRepositoryAdapter.class,
        MemberDailyStatisticsMapperRepositoryAdapter.class
})
public class BatchJobTestApplication {

    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("Asia/Seoul"));
    }
}
