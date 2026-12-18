-- Batch-only read table (AGENTS.md section 6: core logic lives in one
-- place, but the *read path* for the daily stats batch is deliberately
-- separated from the member write table so the batch's COUNT query
-- doesn't compete with login's INSERT traffic on the same table/index).
-- Populated by a synchronous dual-write in the same transaction as the
-- member INSERT (see MemberMapperRepositoryAdapter) — this is read/write
-- table separation within a single DB instance (a lightweight CQRS-lite
-- split), NOT a replica; no replication lag to reason about.
CREATE TABLE member_registration_read (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    member_id BIGINT NOT NULL,
    registered_date DATE NOT NULL,
    created_at TIMESTAMP(6) NOT NULL
);

-- registered_date is a precomputed column (not DATE(created_at) at query
-- time) specifically so this index can be used for an exact-match lookup
-- instead of a function-wrapped column scan.
CREATE INDEX idx_member_registration_read_date ON member_registration_read (registered_date);
