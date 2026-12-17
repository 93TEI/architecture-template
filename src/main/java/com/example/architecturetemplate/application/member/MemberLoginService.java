package com.example.architecturetemplate.application.member;

import com.example.architecturetemplate.domain.member.Member;
import com.example.architecturetemplate.domain.member.MemberRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

/**
 * Core business logic for member login: JIT-provisions a Member row from
 * Keycloak OIDC claims on first login, otherwise returns the existing one.
 *
 * This is the single place this invariant is implemented (AGENTS.md section 6):
 * do not duplicate "find-or-create member by keycloakSub" anywhere else.
 *
 * With 2 WAS instances behind a load balancer, two concurrent first logins
 * of the same new user can both pass the find-empty check before either
 * inserts. The loser's insert then fails the unique constraint on
 * keycloak_sub (see V1__create_member.sql); that race is handled below by
 * re-reading the now-existing row instead of letting the exception surface.
 */
@Service
public class MemberLoginService {

    private final MemberRepository memberRepository;
    private final Clock clock;

    public MemberLoginService(MemberRepository memberRepository, Clock clock) {
        this.memberRepository = memberRepository;
        this.clock = clock;
    }

    public Member loginOrRegister(String keycloakSub, String email, String name) {
        if (keycloakSub == null || keycloakSub.isBlank()) {
            throw new IllegalArgumentException("keycloakSub must not be blank");
        }

        return memberRepository.findByKeycloakSub(keycloakSub)
                .orElseGet(() -> registerNewMember(keycloakSub, email, name));
    }

    private Member registerNewMember(String keycloakSub, String email, String name) {
        try {
            return memberRepository.save(Member.newMember(keycloakSub, email, name, Instant.now(clock)));
        } catch (DataIntegrityViolationException concurrentFirstLogin) {
            return memberRepository.findByKeycloakSub(keycloakSub)
                    .orElseThrow(() -> concurrentFirstLogin);
        }
    }
}
