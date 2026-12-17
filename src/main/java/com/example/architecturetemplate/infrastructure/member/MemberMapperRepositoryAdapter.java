package com.example.architecturetemplate.infrastructure.member;

import com.example.architecturetemplate.domain.member.Member;
import com.example.architecturetemplate.domain.member.MemberRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public class MemberMapperRepositoryAdapter implements MemberRepository {

    private final MemberMapper memberMapper;

    public MemberMapperRepositoryAdapter(MemberMapper memberMapper) {
        this.memberMapper = memberMapper;
    }

    @Override
    public Optional<Member> findByKeycloakSub(String keycloakSub) {
        return Optional.ofNullable(memberMapper.findByKeycloakSub(keycloakSub))
                .map(this::toDomain);
    }

    @Override
    public Member save(Member member) {
        MemberRow row = toRow(member);
        memberMapper.insert(row);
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
