package com.anilkumar.resolveai.security;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtValidationTests {
    private static final String ISSUER = "https://issuer.example.test";
    private static final String AUDIENCE = "resolveai-test";
    private static KeyPair signingKey;
    private static NimbusJwtDecoder decoder;

    @BeforeAll
    static void setUp() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        signingKey = generator.generateKeyPair();
        decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) signingKey.getPublic()).build();
        decoder.setJwtValidator(SecurityConfiguration.tokenValidator(ISSUER, AUDIENCE, "sub"));
    }

    @Test
    void acceptsValidSignedToken() throws Exception {
        assertDoesNotThrow(() -> decoder.decode(sign(validClaims().build(), signingKey)));
    }

    @Test
    void rejectsIncorrectSignature() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String token = sign(validClaims().build(), generator.generateKeyPair());
        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    @Test
    void rejectsMissingOrInvalidIssuer() throws Exception {
        assertRejected(validClaims().issuer(null).build());
        assertRejected(validClaims().issuer("https://other.example.test").build());
    }

    @Test
    void rejectsMissingOrInvalidAudience() throws Exception {
        assertRejected(validClaims().audience((List<String>) null).build());
        assertRejected(validClaims().audience("different-audience").build());
    }

    @Test
    void rejectsMissingBlankOrInvalidSubject() throws Exception {
        assertRejected(validClaims().subject(null).build());
        assertRejected(validClaims().subject(" ").build());
        assertRejected(validClaims().subject("x".repeat(256)).build());
    }

    @Test
    void rejectsMissingExpiredOrNotYetValidTokens() throws Exception {
        assertRejected(validClaims().expirationTime(null).build());
        assertRejected(validClaims().expirationTime(Date.from(Instant.now().minusSeconds(1))).build());
        assertRejected(validClaims().notBeforeTime(Date.from(Instant.now().plusSeconds(120))).build());
        assertRejected(validClaims().claim("exp", "not-a-date").build());
    }

    @Test
    void configuredSubjectAndRoleClaimsAreEnforced() throws Exception {
        var converter = new SecurityConfiguration().authenticationConverter("user_id", "groups");
        Jwt token = Jwt.withTokenValue("synthetic").header("alg", "RS256")
                .claim("user_id", "synthetic-user")
                .claim("groups", List.of("ANALYST", "ADMIN", "UNAUTHORISED"))
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        var authentication = converter.convert(token);
        assertEquals("synthetic-user", authentication.getName());
        assertEquals(Set.of("ROLE_ANALYST", "ROLE_ADMIN"), authentication.getAuthorities().stream()
                .map(Object::toString).collect(java.util.stream.Collectors.toSet()));

        var customValidator = SecurityConfiguration.tokenValidator(ISSUER, AUDIENCE, "user_id");
        decoder.setJwtValidator(customValidator);
        try {
            assertDoesNotThrow(() -> decoder.decode(sign(validClaims().claim("user_id", "synthetic-user").build(),
                    signingKey)));
            assertRejected(validClaims().build());
            assertRejected(validClaims().claim("user_id", List.of("not-a-string")).build());
        } finally {
            decoder.setJwtValidator(SecurityConfiguration.tokenValidator(ISSUER, AUDIENCE, "sub"));
        }
    }

    @Test
    void invalidIdentityConfigurationFailsClosed() {
        var config = new SecurityConfiguration();
        assertThrows(IllegalStateException.class, () -> config.jwtDecoder("", AUDIENCE, "sub"));
        assertThrows(IllegalStateException.class, () -> config.jwtDecoder(ISSUER, "", "sub"));
        assertThrows(IllegalStateException.class, () -> config.jwtDecoder(ISSUER, AUDIENCE, ""));
        assertThrows(IllegalStateException.class,
                () -> config.jwtDecoder("http://issuer.example.test", AUDIENCE, "sub"));
    }

    private void assertRejected(JWTClaimsSet claims) throws Exception {
        String token = sign(claims, signingKey);
        assertThrows(JwtException.class, () -> decoder.decode(token));
    }

    private static JWTClaimsSet.Builder validClaims() {
        return new JWTClaimsSet.Builder().issuer(ISSUER).audience(AUDIENCE).subject("synthetic-analyst")
                .expirationTime(Date.from(Instant.now().plusSeconds(300)));
    }

    private static String sign(JWTClaimsSet claims, KeyPair pair) throws Exception {
        SignedJWT token = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims);
        token.sign(new RSASSASigner((RSAPrivateKey) pair.getPrivate()));
        return token.serialize();
    }
}
