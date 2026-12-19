package com.example.architecturetemplate.testsupport;

import com.example.architecturetemplate.infrastructure.member.MemberMapperRepositoryAdapter;
import com.example.architecturetemplate.infrastructure.statistics.MemberDailyStatisticsMapperRepositoryAdapter;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.oauth2.client.servlet.OAuth2ClientAutoConfiguration;
import org.springframework.context.annotation.Bean;

import java.time.Clock;
import java.time.ZoneId;

/**
 * Shared minimal Spring Boot context for MyBatis mapper integration tests
 * (both infrastructure.member and infrastructure.statistics). Scanning is
 * restricted to exactly those two adapter packages via
 * scanBasePackageClasses, so it never touches infrastructure.config
 * (SecurityConfig) or infrastructure.batch — avoiding the Keycloak OIDC
 * discovery call SecurityConfig's oauth2Login() would otherwise require.
 * OAuth2ClientAutoConfiguration is excluded too: with no SecurityConfig in
 * this context to consume a ClientRegistrationRepository, that
 * autoconfiguration would otherwise still build one from application.yml's
 * Keycloak issuer-uri at startup. Only DataSource/Flyway/MyBatis
 * autoconfiguration plus the classes under test are loaded.
 */
@SpringBootApplication(
        exclude = OAuth2ClientAutoConfiguration.class,
        scanBasePackageClasses = {
                MemberMapperRepositoryAdapter.class,
                MemberDailyStatisticsMapperRepositoryAdapter.class
        }
)
@MapperScan(basePackageClasses = {
        MemberMapperRepositoryAdapter.class,
        MemberDailyStatisticsMapperRepositoryAdapter.class
})
public class MapperTestApplication {

    // Matches AppConfig's production zone (Asia/Seoul) — MemberMapperRepositoryAdapter
    // buckets registered_date by clock.getZone(), so the test context needs
    // the same zone or date-boundary assertions would silently test a zone
    // that production never actually uses.
    @Bean
    public Clock clock() {
        return Clock.system(ZoneId.of("Asia/Seoul"));
    }
}
