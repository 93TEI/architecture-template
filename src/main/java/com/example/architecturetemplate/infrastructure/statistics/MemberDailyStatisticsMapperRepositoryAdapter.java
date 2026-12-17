package com.example.architecturetemplate.infrastructure.statistics;

import com.example.architecturetemplate.domain.statistics.MemberDailyStatistics;
import com.example.architecturetemplate.domain.statistics.MemberDailyStatisticsRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public class MemberDailyStatisticsMapperRepositoryAdapter implements MemberDailyStatisticsRepository {

    private final MemberDailyStatisticsMapper mapper;

    public MemberDailyStatisticsMapperRepositoryAdapter(MemberDailyStatisticsMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public Optional<MemberDailyStatistics> findByStatDate(LocalDate statDate) {
        return Optional.ofNullable(mapper.findByStatDate(statDate)).map(this::toDomain);
    }

    @Override
    public MemberDailyStatistics save(MemberDailyStatistics statistics) {
        MemberDailyStatisticsRow row = toRow(statistics);
        mapper.insert(row);
        return new MemberDailyStatistics(row.getId(), statistics.statDate(), statistics.newMemberCount(), statistics.createdAt());
    }

    private MemberDailyStatistics toDomain(MemberDailyStatisticsRow row) {
        return new MemberDailyStatistics(row.getId(), row.getStatDate(), row.getNewMemberCount(), row.getCreatedAt());
    }

    private MemberDailyStatisticsRow toRow(MemberDailyStatistics statistics) {
        MemberDailyStatisticsRow row = new MemberDailyStatisticsRow();
        row.setId(statistics.id());
        row.setStatDate(statistics.statDate());
        row.setNewMemberCount(statistics.newMemberCount());
        row.setCreatedAt(statistics.createdAt());
        return row;
    }
}
