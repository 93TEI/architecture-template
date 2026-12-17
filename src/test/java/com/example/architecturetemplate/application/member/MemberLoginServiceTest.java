package com.example.architecturetemplate.application.member;

import com.example.architecturetemplate.domain.member.Member;
import com.example.architecturetemplate.domain.member.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

class MemberLoginServiceTest {

    private final MemberRepository memberRepository = mock(MemberRepository.class);
    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-12-17T00:00:00Z"), ZoneOffset.UTC);
    private final MemberLoginService sut = new MemberLoginService(memberRepository, fixedClock);

    @Test
    void 첫_로그인이면_신규_회원을_생성해서_저장한다() {
        String sub = "keycloak-sub-1";
        given(memberRepository.findByKeycloakSub(sub)).willReturn(Optional.empty());
        Member savedMember = new Member(1L, sub, "user@example.com", "홍길동", Instant.now(fixedClock));
        given(memberRepository.save(any(Member.class))).willReturn(savedMember);

        Member result = sut.loginOrRegister(sub, "user@example.com", "홍길동");

        assertThat(result).isEqualTo(savedMember);
        verify(memberRepository).save(argThat((Member m) ->
                m.id() == null
                        && m.keycloakSub().equals(sub)
                        && m.email().equals("user@example.com")
                        && m.name().equals("홍길동")
                        && m.createdAt().equals(Instant.now(fixedClock))
        ));
    }

    @Test
    void 기존_회원이면_신규_저장없이_기존_회원을_그대로_반환한다() {
        String sub = "keycloak-sub-2";
        Member existing = new Member(5L, sub, "old@example.com", "기존회원", Instant.parse("2026-01-01T00:00:00Z"));
        given(memberRepository.findByKeycloakSub(sub)).willReturn(Optional.of(existing));

        Member result = sut.loginOrRegister(sub, "new-email-from-idp@example.com", "새이름");

        assertThat(result).isEqualTo(existing);
        verify(memberRepository, never()).save(any());
    }

    @Test
    void 두_WAS_인스턴스가_동시에_첫_로그인을_처리해서_저장이_유니크_제약에_걸리면_경합에서_이긴_쪽이_저장한_회원을_재조회해서_반환한다() {
        String sub = "keycloak-sub-race";
        Member winnerSavedMember = new Member(9L, sub, "race@example.com", "경합회원", Instant.now(fixedClock));
        given(memberRepository.findByKeycloakSub(sub)).willReturn(Optional.empty(), Optional.of(winnerSavedMember));
        given(memberRepository.save(any(Member.class))).willThrow(new DataIntegrityViolationException("duplicate key: keycloak_sub"));

        Member result = sut.loginOrRegister(sub, "race@example.com", "경합회원");

        assertThat(result).isEqualTo(winnerSavedMember);
        verify(memberRepository, times(2)).findByKeycloakSub(sub);
    }

    @Test
    void keycloakSub이_비어있으면_예외를_던지고_저장소를_건드리지_않는다() {
        assertThrows(IllegalArgumentException.class,
                () -> sut.loginOrRegister(" ", "a@a.com", "name"));

        verifyNoInteractions(memberRepository);
    }
}
