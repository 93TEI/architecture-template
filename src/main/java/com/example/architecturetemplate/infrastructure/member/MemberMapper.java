package com.example.architecturetemplate.infrastructure.member;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;

@Mapper
public interface MemberMapper {

    MemberRow findByKeycloakSub(@Param("keycloakSub") String keycloakSub);

    void insert(MemberRow row);

    long countCreatedOn(@Param("date") LocalDate date);
}
