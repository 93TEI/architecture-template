package com.example.architecturetemplate.infrastructure.statistics;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;

@Mapper
public interface MemberDailyStatisticsMapper {

    MemberDailyStatisticsRow findByStatDate(@Param("statDate") LocalDate statDate);

    void insert(MemberDailyStatisticsRow row);
}
