package com.example.architecturetemplate.infrastructure.config;

import com.example.architecturetemplate.domain.member.MemberRepository;
import com.example.architecturetemplate.testsupport.SecurityConfigTestApplication;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizationRequestRepository;
import org.springframework.security.oauth2.client.web.HttpSessionOAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * AGENTS.md section 2/9 (self-review item 9): SecurityConfig's filter chain
 * was defined but had no test exercising it. This verifies the parts that
 * actually matter for this stack's AGENTS.md requirements: permitAll paths
 * stay open, everything else forces the Keycloak OAuth2 login redirect, and
 * the OAuth2 client repositories are the session-backed implementations
 * (not an unconfigured, possibly in-memory-only, default) — see
 * SecurityConfig's own Javadoc for why that distinction matters with 2 WAS
 * instances behind a load balancer.
 */
@SpringBootTest(classes = SecurityConfigTestApplication.class, webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@TestPropertySource(properties = {
        "spring.session.store-type=none",
        "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration,org.springframework.boot.autoconfigure.data.redis.RedisReactiveAutoConfiguration"
})
class SecurityConfigTest {

    @MockBean
    private MemberRepository memberRepository;

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private AuthorizationRequestRepository<OAuth2AuthorizationRequest> authorizationRequestRepository;

    @Autowired
    private OAuth2AuthorizedClientRepository authorizedClientRepository;

    private MockMvc mockMvc() {
        return MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .apply(springSecurity())
                .build();
    }

    @Test
    void permitAll로_지정한_홈_경로는_인증없이_200으로_응답한다() throws Exception {
        mockMvc().perform(get("/"))
                .andExpect(status().isOk());
    }

    @Test
    void permitAll에_없는_경로는_인증없이_접근시_키클락_로그인으로_리다이렉트된다() throws Exception {
        mockMvc().perform(get("/some-protected-path"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/oauth2/authorization/keycloak"));
    }

    @Test
    void OAuth2_인가요청_저장소는_세션_기반_구현체다() {
        assertThat(authorizationRequestRepository)
                .isInstanceOf(HttpSessionOAuth2AuthorizationRequestRepository.class);
    }

    @Test
    void OAuth2_인가된_클라이언트_저장소는_세션_기반_구현체다() {
        assertThat(authorizedClientRepository)
                .isInstanceOf(HttpSessionOAuth2AuthorizedClientRepository.class);
    }

    @Test
    void 로그아웃하면_세션이_무효화된다() throws Exception {
        MockHttpSession session = new MockHttpSession();

        mockMvc().perform(post("/logout").session(session)
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(session.isInvalid()).isTrue();
    }
}
