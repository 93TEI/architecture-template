package com.example.architecturetemplate.presentation;

import com.example.architecturetemplate.domain.member.MemberRepository;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class HomeController {

    private final MemberRepository memberRepository;

    public HomeController(MemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    @GetMapping("/")
    public String home(@AuthenticationPrincipal OidcUser oidcUser, Model model) {
        model.addAttribute("loggedIn", oidcUser != null);
        // oidcUser.getName() is the "sub" claim (nameAttributeKey), not a
        // display name — look the DB member up instead (see
        // CustomOidcUserService's Javadoc for why it stopped overriding
        // getName() itself).
        String memberName = oidcUser != null
                ? memberRepository.findByKeycloakSub(oidcUser.getSubject()).map(member -> member.name()).orElse(null)
                : null;
        model.addAttribute("memberName", memberName);
        return "home";
    }
}
