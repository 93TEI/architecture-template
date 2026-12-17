package com.example.architecturetemplate.domain.statistics;

import java.time.LocalDate;
import java.util.Optional;

public interface MemberDailyStatisticsRepository {

    Optional<MemberDailyStatistics> findByStatDate(LocalDate statDate);

    MemberDailyStatistics save(MemberDailyStatistics statistics);
}
