package com.example.architecturetemplate.testsupport;

import com.example.architecturetemplate.application.member.MemberLoginService;
import com.example.architecturetemplate.infrastructure.config.CustomOidcUserService;
import com.example.architecturetemplate.infrastructure.config.SecurityConfig;
import com.example.architecturetemplate.presentation.HomeController;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.batch.BatchAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.security.oauth2.client.servlet.OAuth2ClientAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

import java.time.Clock;

/**
 * Minimal context for SecurityConfigTest: only the filter chain, the
 * controller it guards, and the OIDC user service it wires in — not the
 * whole app (no DataSource/Flyway/MyBatis/Redis needed to prove the
 * filter chain itself behaves correctly). OAuth2ClientAutoConfiguration
 * is excluded because it would otherwise perform a real OIDC discovery
 * HTTP call against application.yml's keycloak issuer-uri at context
 * startup; a static ClientRegistration below replaces it with no
 * network access required.
 *
 * MemberLoginService is imported as a REAL bean (not @MockBean'd) on
 * purpose: it's a concrete class with no interface, and Mockito's inline
 * mock maker (needed to mock a concrete class) cannot retransform
 * bytecode on this JDK (ByteBuddy's supported ceiling trails the
 * project's Java version) — the test instead mocks only
 * MemberRepository, the interface CustomOidcUserService's dependency
 * chain actually bottoms out on.
 */
@Configuration
@EnableAutoConfiguration(exclude = {
        OAuth2ClientAutoConfiguration.class,
        DataSourceAutoConfiguration.class,
        FlywayAutoConfiguration.class,
        BatchAutoConfiguration.class
})
@Import({SecurityConfig.class, CustomOidcUserService.class, HomeController.class, MemberLoginService.class})
public class SecurityConfigTestApplication {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public ClientRegistrationRepository clientRegistrationRepository() {
        ClientRegistration keycloak = ClientRegistration.withRegistrationId("keycloak")
                .clientId("architecture-template")
                .clientSecret("test-secret")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("{baseUrl}/login/oauth2/code/{registrationId}")
                .scope("openid", "profile", "email")
                .authorizationUri("http://localhost:8080/realms/test/protocol/openid-connect/auth")
                .tokenUri("http://localhost:8080/realms/test/protocol/openid-connect/token")
                .userInfoUri("http://localhost:8080/realms/test/protocol/openid-connect/userinfo")
                .jwkSetUri("http://localhost:8080/realms/test/protocol/openid-connect/certs")
                .userNameAttributeName("sub")
                .build();
        return new InMemoryClientRegistrationRepository(keycloak);
    }
}
