package com.example.architecturetemplate.infrastructure.statistics;

import com.example.architecturetemplate.domain.statistics.MemberDailyStatistics;
import com.example.architecturetemplate.domain.statistics.MemberDailyStatisticsRepository;
import com.example.architecturetemplate.testsupport.MapperTestApplication;
import org.junit.jupiter.api.Test;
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

@Testcontainers
@SpringBootTest(classes = MapperTestApplication.class)
class MemberDailyStatisticsMapperRepositoryAdapterTest {

    @Container
    @ServiceConnection
    static final MariaDBContainer<?> MARIADB = new MariaDBContainer<>("mariadb:11.4");

    private final MemberDailyStatisticsRepository sut;

    @Autowired
    MemberDailyStatisticsMapperRepositoryAdapterTest(MemberDailyStatisticsRepository sut) {
        this.sut = sut;
    }

    @Test
    void 저장한_통계를_날짜로_다시_조회할_수_있다() {
        LocalDate statDate = LocalDate.of(2026, 1, 1).plusDays(System.nanoTime() % 1000);
        MemberDailyStatistics statistics = MemberDailyStatistics.of(statDate, 7L, Instant.now());

        MemberDailyStatistics saved = sut.save(statistics);
        Optional<MemberDailyStatistics> found = sut.findByStatDate(statDate);

        assertThat(saved.id()).isNotNull();
        assertThat(found).isPresent();
        assertThat(found.get().newMemberCount()).isEqualTo(7L);
    }

    @Test
    void 저장된_적_없는_날짜는_빈_Optional을_반환한다() {
        LocalDate neverUsedDate = LocalDate.of(1999, 1, 1);

        Optional<MemberDailyStatistics> found = sut.findByStatDate(neverUsedDate);

        assertThat(found).isEmpty();
    }
}
