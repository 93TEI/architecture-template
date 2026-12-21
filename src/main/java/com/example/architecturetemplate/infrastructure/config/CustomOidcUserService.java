package com.example.architecturetemplate.infrastructure.config;

import com.example.architecturetemplate.application.member.MemberLoginService;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;

/**
 * On every successful Keycloak OIDC login, delegates to {@link MemberLoginService}
 * (the single place the find-or-create-member invariant lives) so the member
 * table stays in sync with Keycloak without a separate registration flow.
 *
 * Returns the delegate's plain OidcUser as-is — it used to wrap it in an
 * anonymous DefaultOidcUser subclass to make getName() return the DB
 * member's name, but that principal is what HttpSessionSecurityContextRepository
 * persists into Redis on every request, and an anonymous class has no stable
 * type name / no-arg constructor, so Jackson's allowlist-based deserializer
 * rejected it the moment a second request tried to read the session back
 * ("CustomOidcUserService$1 ... is not in the allowlist") — caught only by
 * actually logging in through Keycloak with Redis sessions enabled, not by
 * any mock-based test. Callers that want the DB display name now look it up
 * via MemberRepository#findByKeycloakSub(oidcUser.getSubject()) instead (see
 * HomeController) — the standard, Jackson-supported OidcUser carries the sub
 * needed for that lookup either way.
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

        memberLoginService.loginOrRegister(
                oidcUser.getSubject(),
                oidcUser.getEmail(),
                oidcUser.getFullName() != null ? oidcUser.getFullName() : oidcUser.getPreferredUsername()
        );

        return oidcUser;
    }
}
