package com.example.architecturetemplate.infrastructure.config;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.oauth2.sdk.util.OrderedJSONObject;
import net.minidev.json.JSONArray;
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
 *
 * ClientRegistration built via a real OIDC issuer (ClientRegistrations
 * .fromOidcIssuerLocation, which Spring Boot uses for the Keycloak
 * issuer-uri in application.yml) embeds the raw discovery-document JSON in
 * ProviderDetails#getConfigurationMetadata() as nimbus/json-smart types —
 * OrderedJSONObject (a HashMap subclass) and JSONArray (an ArrayList
 * subclass) — neither of which SecurityJackson2Modules' allowlist knows
 * about, so GenericJackson2JsonRedisSerializer's default typing refuses to
 * deserialize them ("is not in the allowlist"). A ClientRegistration built
 * by hand in a test (no discovery call) never populates that metadata map,
 * which is why RedisSessionConfigTest's round-trip passed while the real
 * Keycloak login flow 500'd. The mixin below turns off default typing
 * (no "@class" marker written) for just these two types — they then
 * serialize through their natural Map/List serializer, and since nothing
 * else in the object graph declares its field as exactly OrderedJSONObject
 * or JSONArray (configurationMetadata is declared as Map&lt;String, Object&gt;),
 * Jackson reads the untyped JSON back as a plain LinkedHashMap/ArrayList —
 * which is all callers of getConfigurationMetadata() ever need. (A
 * "serialize/deserialize as LinkedHashMap/ArrayList" mixin was tried first
 * and rejected: Jackson's type-narrowing check requires the "as" target to
 * be a subtype of the original, so it fails for JSONArray -> ArrayList,
 * which aren't related by inheritance.)
 */
@Configuration
public class RedisSessionConfig {

    @JsonTypeInfo(use = JsonTypeInfo.Id.NONE)
    private abstract static class NoDefaultTypingMixin {
    }

    @Bean
    public RedisSerializer<Object> springSessionDefaultRedisSerializer() {
        ObjectMapper objectMapper = new ObjectMapper();
        objectMapper.registerModules(SecurityJackson2Modules.getModules(getClass().getClassLoader()));
        objectMapper.registerModule(new OAuth2ClientJackson2Module());
        objectMapper.registerModule(new WebServletJackson2Module());
        objectMapper.addMixIn(OrderedJSONObject.class, NoDefaultTypingMixin.class);
        objectMapper.addMixIn(JSONArray.class, NoDefaultTypingMixin.class);
        return new GenericJackson2JsonRedisSerializer(objectMapper);
    }
}
