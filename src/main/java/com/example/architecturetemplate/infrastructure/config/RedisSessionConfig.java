package com.example.architecturetemplate.infrastructure.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.security.jackson2.SecurityJackson2Modules;
import org.springframework.security.oauth2.client.jackson2.OAuth2ClientJackson2Module;
import org.springframework.security.web.jackson2.WebServletJackson2Module;

/**
 * Backs HttpSession with Redis (AGENTS.md section 2). Spring Boot already
 * activates Redis-backed sessions on its own via the
 * {@code spring.session.store-type=redis} property (see application.yml) —
 * adding {@code @EnableRedisHttpSession} here as well would double-register
 * the same Spring Session beans, so this class only overrides the serializer.
 *
 * The default Spring Session Redis serializer is Java serialization, which
 * would serialize the Keycloak-issued OAuth2 tokens (held inside the session
 * via HttpSessionOAuth2AuthorizedClientRepository) as raw Java objects.
 * Overriding it with a JSON serializer keeps what lands in Redis inspectable
 * and avoids Java-serialization-specific risks. Spring Security's own
 * classes (OAuth2AuthorizedClient, OAuth2AccessToken, SecurityContext, ...)
 * are not Jackson-serializable out of the box; SecurityJackson2Modules plus
 * the OAuth2 client and web-servlet modules register the mix-ins that make
 * them so. See RedisSessionConfigTest for a round-trip check against these
 * exact classes.
 */
@Configuration
public class RedisSessionConfig {

    @Bean
    public RedisSerializer<Object> springSessionDefaultRedisSerializer() {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModules(SecurityJackson2Modules.getModules(getClass().getClassLoader()));
        objectMapper.registerModule(new OAuth2ClientJackson2Module());
        objectMapper.registerModule(new WebServletJackson2Module());
        return new GenericJackson2JsonRedisSerializer(objectMapper);
    }
}
