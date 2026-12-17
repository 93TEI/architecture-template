package com.example.architecturetemplate.domain.member;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Port — implemented by the MyBatis adapter in infrastructure.member.
 */
public interface MemberRepository {

    Optional<Member> findByKeycloakSub(String keycloakSub);

    Member save(Member member);

    long countCreatedOn(LocalDate date);
}
