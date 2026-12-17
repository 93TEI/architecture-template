CREATE TABLE member (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    keycloak_sub VARCHAR(100) NOT NULL,
    email VARCHAR(255) NOT NULL,
    name VARCHAR(100) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_member_keycloak_sub UNIQUE (keycloak_sub)
);
