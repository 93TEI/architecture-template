package com.example.architecturetemplate.infrastructure.member;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;
import java.time.LocalDate;

@Mapper
public interface MemberMapper {

    MemberRow findByKeycloakSub(@Param("keycloakSub") String keycloakSub);

    void insert(MemberRow row);

    void insertRegistrationRead(@Param("memberId") Long memberId, @Param("registeredDate") LocalDate registeredDate,
            @Param("createdAt") Instant createdAt);

    long countCreatedOn(@Param("date") LocalDate date);
}
