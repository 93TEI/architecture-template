package com.example.architecturetemplate.infrastructure.config;

import com.example.architecturetemplate.application.member.MemberLoginService;
import com.example.architecturetemplate.domain.member.Member;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;

/**
 * On every successful Keycloak OIDC login, delegates to {@link MemberLoginService}
 * (the single place the find-or-create-member invariant lives) so the member
 * table stays in sync with Keycloak without a separate registration flow.
 */
@Component
public class CustomOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {

    private final OidcUserService delegate = new OidcUserService();
    private final MemberLoginService memberLoginService;

    public CustomOidcUserService(MemberLoginService memberLoginService) {
        this.memberLoginService = memberLoginService;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest userRequest) {
        OidcUser oidcUser = delegate.loadUser(userRequest);

        Member member = memberLoginService.loginOrRegister(
                oidcUser.getSubject(),
                oidcUser.getEmail(),
                oidcUser.getFullName() != null ? oidcUser.getFullName() : oidcUser.getPreferredUsername()
        );

        return new DefaultOidcUser(oidcUser.getAuthorities(), oidcUser.getIdToken(), oidcUser.getUserInfo(), "sub") {
            @Override
            public String getName() {
                return member.name();
            }
        };
    }
}
