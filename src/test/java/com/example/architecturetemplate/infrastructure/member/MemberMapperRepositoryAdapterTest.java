package com.example.architecturetemplate.infrastructure.member;

import com.example.architecturetemplate.domain.member.Member;
import com.example.architecturetemplate.domain.member.MemberRepository;
import com.example.architecturetemplate.testsupport.MapperTestApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.MariaDBContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
@SpringBootTest(classes = MapperTestApplication.class)
class MemberMapperRepositoryAdapterTest {

    @Container
    @ServiceConnection
    static final MariaDBContainer<?> MARIADB = new MariaDBContainer<>("mariadb:11.4");

    private final MemberRepository sut;
    private final JdbcTemplate jdbcTemplate;

    @Autowired
    MemberMapperRepositoryAdapterTest(MemberRepository sut, JdbcTemplate jdbcTemplate) {
        this.sut = sut;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Test
    void 저장한_회원을_keycloakSub으로_다시_조회할_수_있다() {
        String sub = "integration-sub-" + System.nanoTime();
        Member member = Member.newMember(sub, "test@example.com", "통합테스트회원", Instant.now());

        Member saved = sut.save(member);
        Optional<Member> found = sut.findByKeycloakSub(sub);

        assertThat(saved.id()).isNotNull();
        assertThat(found).isPresent();
        assertThat(found.get().keycloakSub()).isEqualTo(sub);
        assertThat(found.get().email()).isEqualTo("test@example.com");
    }

    @Test
    void 존재하지_않는_keycloakSub은_빈_Optional을_반환한다() {
        Optional<Member> found = sut.findByKeycloakSub("no-such-sub-" + System.nanoTime());

        assertThat(found).isEmpty();
    }

    @Test
    void 특정_날짜에_생성된_회원_수를_센다() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Instant createdAt = today.atStartOfDay(ZoneOffset.UTC).toInstant().plusSeconds(60);
        String sub = "count-sub-" + System.nanoTime();
        sut.save(Member.newMember(sub, "count@example.com", "카운트회원", createdAt));

        long before = sut.countCreatedOn(today);
        sut.save(Member.newMember(sub + "-2", "count2@example.com", "카운트회원2", createdAt));
        long after = sut.countCreatedOn(today);

        assertThat(after).isEqualTo(before + 1);
    }

    @Test
    void 회원_저장시_배치_전용_read_테이블에도_같은_트랜잭션으로_동시에_기록된다() {
        String sub = "dual-write-sub-" + System.nanoTime();
        Instant createdAt = Instant.now();
        Member member = Member.newMember(sub, "dual@example.com", "이중쓰기회원", createdAt);

        Member saved = sut.save(member);

        Long readRowCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM member_registration_read WHERE member_id = ?",
                Long.class, saved.id());
        LocalDate expectedDate = createdAt.atZone(ZoneOffset.UTC).toLocalDate();
        LocalDate storedDate = jdbcTemplate.queryForObject(
                "SELECT registered_date FROM member_registration_read WHERE member_id = ?",
                LocalDate.class, saved.id());

        assertThat(readRowCount).isEqualTo(1L);
        assertThat(storedDate).isEqualTo(expectedDate);
    }
}
