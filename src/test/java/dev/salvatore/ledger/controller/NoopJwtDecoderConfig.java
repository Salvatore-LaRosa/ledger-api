package dev.salvatore.ledger.controller;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;

/**
 * The security configuration needs a JwtDecoder bean, which controller slice tests do not load.
 * Authentication in those tests is simulated, so the decoder rejects every real token.
 */
@TestConfiguration(proxyBeanMethods = false)
public class NoopJwtDecoderConfig {

    @Bean
    JwtDecoder jwtDecoder() {
        return token -> {
            throw new BadJwtException("JWT decoding is not available in slice tests");
        };
    }
}