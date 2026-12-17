package com.example.architecturetemplate.infrastructure.config;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * AGENTS.md section 2: Redis stores the HttpSession, and the Keycloak-issued
 * OAuth2 tokens live inside that session as an OAuth2AuthorizedClient (via
 * HttpSessionOAuth2AuthorizedClientRepository). This proves the JSON
 * serializer actually configured for that session store can round-trip that
 * exact object — not just arbitrary POJOs — since Spring Security's classes
 * need the SecurityJackson2Modules/OAuth2ClientJackson2Module mix-ins to be
 * Jackson-serializable at all.
 */
class RedisSessionConfigTest {

    private final RedisSerializer<Object> serializer = new RedisSessionConfig().springSessionDefaultRedisSerializer();

    @Test
    void OAuth2AuthorizedClient를_직렬화하고_역직렬화하면_토큰_정보가_그대로_보존된다() {
        ClientRegistration clientRegistration = ClientRegistration.withRegistrationId("keycloak")
                .clientId("architecture-template")
                .clientSecret("secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .authorizationUri("http://localhost:8080/realms/test/protocol/openid-connect/auth")
                .tokenUri("http://localhost:8080/realms/test/protocol/openid-connect/token")
                .build();

        OAuth2AccessToken accessToken = new OAuth2AccessToken(
                OAuth2AccessToken.TokenType.BEARER,
                "access-token-value",
                Instant.parse("2026-12-17T00:00:00Z"),
                Instant.parse("2026-12-17T01:00:00Z")
        );

        OAuth2AuthorizedClient original = new OAuth2AuthorizedClient(clientRegistration, "keycloak-sub-1", accessToken);

        byte[] serialized = serializer.serialize(original);
        Object deserialized = serializer.deserialize(serialized);

        assertThat(deserialized).isInstanceOf(OAuth2AuthorizedClient.class);
        OAuth2AuthorizedClient result = (OAuth2AuthorizedClient) deserialized;
        assertThat(result.getPrincipalName()).isEqualTo("keycloak-sub-1");
        assertThat(result.getAccessToken().getTokenValue()).isEqualTo("access-token-value");
        assertThat(result.getClientRegistration().getRegistrationId()).isEqualTo("keycloak");
    }
}
