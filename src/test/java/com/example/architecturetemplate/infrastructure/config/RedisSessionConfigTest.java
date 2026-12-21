package com.example.architecturetemplate.infrastructure.config;

import com.nimbusds.oauth2.sdk.util.OrderedJSONObject;
import net.minidev.json.JSONArray;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;

import java.time.Instant;
import java.util.List;
import java.util.Map;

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

    // Reproduces a real 500 found by actually logging in through Keycloak
    // (not a mocked flow): ClientRegistrations.fromOidcIssuerLocation, which
    // Spring Boot uses for the real Keycloak issuer-uri, stores the raw OIDC
    // discovery document as nimbus/json-smart types (OrderedJSONObject,
    // JSONArray) in providerConfigurationMetadata. The hand-built
    // ClientRegistration above never populates that field, so it alone
    // can't catch this — this test fills it in explicitly, the way a real
    // discovery call does.
    @Test
    void 실제_OIDC_디스커버리_메타데이터를_포함한_ClientRegistration도_직렬화_역직렬화된다() {
        OrderedJSONObject discoveryMetadata = new OrderedJSONObject();
        discoveryMetadata.put("issuer", "http://localhost:8080/realms/test");
        JSONArray supportedScopes = new JSONArray();
        supportedScopes.add("openid");
        supportedScopes.add("profile");
        discoveryMetadata.put("scopes_supported", supportedScopes);

        ClientRegistration clientRegistration = ClientRegistration.withRegistrationId("keycloak")
                .clientId("architecture-template")
                .clientSecret("secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .authorizationUri("http://localhost:8080/realms/test/protocol/openid-connect/auth")
                .tokenUri("http://localhost:8080/realms/test/protocol/openid-connect/token")
                .providerConfigurationMetadata(discoveryMetadata)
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
        Map<String, Object> resultMetadata = ((OAuth2AuthorizedClient) deserialized)
                .getClientRegistration().getProviderDetails().getConfigurationMetadata();
        assertThat(resultMetadata).containsEntry("issuer", "http://localhost:8080/realms/test");
        List<Object> scopesSupported = (List<Object>) resultMetadata.get("scopes_supported");
        assertThat(scopesSupported).containsExactly("openid", "profile");
    }
}
