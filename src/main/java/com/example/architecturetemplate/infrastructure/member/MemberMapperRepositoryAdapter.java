package com.example.architecturetemplate.infrastructure.member;

import com.example.architecturetemplate.domain.member.Member;
import com.example.architecturetemplate.domain.member.MemberRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

@Repository
public class MemberMapperRepositoryAdapter implements MemberRepository {

    private final MemberMapper memberMapper;
    private final Clock clock;

    public MemberMapperRepositoryAdapter(MemberMapper memberMapper, Clock clock) {
        this.memberMapper = memberMapper;
        this.clock = clock;
    }

    @Override
    public Optional<Member> findByKeycloakSub(String keycloakSub) {
        return Optional.ofNullable(memberMapper.findByKeycloakSub(keycloakSub))
                .map(this::toDomain);
    }

    // @Transactional so the member insert and the read-table dual-write
    // below commit or roll back together — a member that exists in
    // `member` but is missing from `member_registration_read` (or vice
    // versa) would silently corrupt the batch's daily count.
    @Override
    @Transactional
    public Member save(Member member) {
        MemberRow row = toRow(member);
        memberMapper.insert(row);
        // registered_date is bucketed in the app's own zone (clock.getZone(),
        // Asia/Seoul — see AppConfig), not UTC: it must match the zone the
        // daily batch's "yesterday" is computed in
        // (MemberDailyStatisticsScheduler), or a member registered right
        // after Seoul midnight would be miscounted into the wrong day.
        LocalDate registeredDate = row.getCreatedAt().atZone(clock.getZone()).toLocalDate();
        memberMapper.insertRegistrationRead(row.getId(), registeredDate, row.getCreatedAt());
        return member.withId(row.getId());
    }

    @Override
    public long countCreatedOn(LocalDate date) {
        return memberMapper.countCreatedOn(date);
    }

    private Member toDomain(MemberRow row) {
        return new Member(row.getId(), row.getKeycloakSub(), row.getEmail(), row.getName(), row.getCreatedAt());
    }

    private MemberRow toRow(Member member) {
        MemberRow row = new MemberRow();
        row.setId(member.id());
        row.setKeycloakSub(member.keycloakSub());
        row.setEmail(member.email());
        row.setName(member.name());
        row.setCreatedAt(member.createdAt());
        return row;
    }
}
