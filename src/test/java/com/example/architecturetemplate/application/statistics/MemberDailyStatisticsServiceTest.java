package com.example.architecturetemplate.application.statistics;

import com.example.architecturetemplate.domain.member.MemberRepository;
import com.example.architecturetemplate.domain.statistics.MemberDailyStatistics;
import com.example.architecturetemplate.domain.statistics.MemberDailyStatisticsRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

class MemberDailyStatisticsServiceTest {

    private final MemberRepository memberRepository = mock(MemberRepository.class);
    private final MemberDailyStatisticsRepository statisticsRepository = mock(MemberDailyStatisticsRepository.class);
    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-12-17T00:00:00Z"), ZoneOffset.UTC);
    private final MemberDailyStatisticsService sut =
            new MemberDailyStatisticsService(memberRepository, statisticsRepository, fixedClock);

    @Test
    void 해당_날짜_통계가_없으면_신규_회원수를_집계해서_저장한다() {
        LocalDate targetDate = LocalDate.of(2026, 12, 16);
        given(statisticsRepository.findByStatDate(targetDate)).willReturn(Optional.empty());
        given(memberRepository.countCreatedOn(targetDate)).willReturn(3L);
        MemberDailyStatistics saved = MemberDailyStatistics.of(targetDate, 3L, Instant.now(fixedClock));
        given(statisticsRepository.save(any())).willReturn(saved);

        MemberDailyStatistics result = sut.aggregate(targetDate);

        assertThat(result).isEqualTo(saved);
        verify(statisticsRepository).save(argThat(s -> s.statDate().equals(targetDate) && s.newMemberCount() == 3L));
    }

    @Test
    void 해당_날짜_통계가_이미_있으면_재집계하지_않고_기존_값을_반환한다() {
        LocalDate targetDate = LocalDate.of(2026, 12, 16);
        MemberDailyStatistics existing = MemberDailyStatistics.of(targetDate, 10L, Instant.now(fixedClock));
        given(statisticsRepository.findByStatDate(targetDate)).willReturn(Optional.of(existing));

        MemberDailyStatistics result = sut.aggregate(targetDate);

        assertThat(result).isEqualTo(existing);
        verify(memberRepository, never()).countCreatedOn(any());
        verify(statisticsRepository, never()).save(any());
    }

    @Test
    void 두_WAS_인스턴스가_동시에_같은_날짜를_집계해서_저장이_유니크_제약에_걸리면_경합에서_이긴_쪽의_통계를_재조회해서_반환한다() {
        LocalDate targetDate = LocalDate.of(2026, 12, 16);
        MemberDailyStatistics winnerSaved = MemberDailyStatistics.of(targetDate, 5L, Instant.now(fixedClock));
        given(statisticsRepository.findByStatDate(targetDate)).willReturn(Optional.empty(), Optional.of(winnerSaved));
        given(memberRepository.countCreatedOn(targetDate)).willReturn(5L);
        given(statisticsRepository.save(any())).willThrow(new DataIntegrityViolationException("duplicate key: stat_date"));

        MemberDailyStatistics result = sut.aggregate(targetDate);

        assertThat(result).isEqualTo(winnerSaved);
        verify(statisticsRepository, times(2)).findByStatDate(targetDate);
    }
}
