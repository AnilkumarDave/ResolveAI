package com.anilkumar.resolveai.security;

import java.net.URI;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.NullSecurityContextRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

@Configuration
public class SecurityConfiguration {
    private static final Set<String> ROLES = Set.of("ANALYST", "ADMIN");

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            Converter<Jwt, AbstractAuthenticationToken> converter
    ) throws Exception {
        var api = PathPatternRequestMatcher.withDefaults().matcher("/api/**");

        var bearer = new DefaultBearerTokenResolver();
        bearer.setAllowFormEncodedBodyParameter(false);
        bearer.setAllowUriQueryParameter(false);

        return http
                .csrf(csrf -> csrf.ignoringRequestMatchers(api))
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .securityContext(context ->
                        context.securityContextRepository(new NullSecurityContextRepository()))
                .requestCache(cache -> cache.disable())
                .formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable())
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers(api)
                            .hasAnyAuthority("ROLE_ANALYST", "ROLE_ADMIN")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(resource -> resource
                        .bearerTokenResolver(bearer)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
                .build();
    }

    @Bean
    JwtDecoder jwtDecoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer,
            @Value("${resolveai.security.audience}") String audience,
            @Value("${resolveai.security.subject-claim}") String subjectClaim
    ) {
        if (issuer.isBlank() || audience.isBlank() || subjectClaim.isBlank()) {
            throw new IllegalStateException(
                    "Trusted issuer, audience and subject claim are required");
        }

        URI issuerUri = URI.create(issuer);
        if (!"https".equalsIgnoreCase(issuerUri.getScheme())
                || issuerUri.getHost() == null
                || issuerUri.getUserInfo() != null
                || issuerUri.getQuery() != null
                || issuerUri.getFragment() != null) {
            throw new IllegalStateException("Trusted issuer must be an HTTPS issuer URL");
        }

        NimbusJwtDecoder decoder = NimbusJwtDecoder.withIssuerLocation(issuer).build();
        decoder.setJwtValidator(tokenValidator(issuer, audience, subjectClaim));
        return decoder;
    }

    static OAuth2TokenValidator<Jwt> tokenValidator(
            String issuer, String audience, String subjectClaim
    ) {
        OAuth2TokenValidator<Jwt> requiredClaims = token -> {
            Object subject = token.getClaims().get(subjectClaim);
            if (token.getExpiresAt() == null
                    || token.getAudience() == null
                    || !token.getAudience().contains(audience)
                    || !(subject instanceof String value)
                    || value.isBlank()
                    || value.length() > 255) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "Required token claims are invalid", null));
            }
            return OAuth2TokenValidatorResult.success();
        };

        return new DelegatingOAuth2TokenValidator<>(
                new JwtIssuerValidator(issuer),
                new JwtTimestampValidator(Duration.ZERO),
                requiredClaims);
    }

    @Bean
    Converter<Jwt, AbstractAuthenticationToken> authenticationConverter(
            @Value("${resolveai.security.subject-claim}") String subjectClaim,
            @Value("${resolveai.security.roles-claim}") String rolesClaim
    ) {
        if (subjectClaim.isBlank() || rolesClaim.isBlank()) {
            throw new IllegalStateException("JWT claim mappings are required");
        }

        return token -> {
            Object value = token.getClaims().get(subjectClaim);
            if (!(value instanceof String subject)
                    || subject.isBlank()
                    || subject.length() > 255) {
                throw new BadCredentialsException("Invalid token subject");
            }

            Object claim = token.getClaims().get(rolesClaim);
            Collection<?> roles = claim instanceof Collection<?> values ? values : List.of();
            var authorities = roles.stream()
                    .filter(String.class::isInstance)
                    .map(String.class::cast)
                    .filter(ROLES::contains)
                    .distinct()
                    .map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                    .toList();

            return new JwtAuthenticationToken(token, authorities, subject);
        };
    }
}
