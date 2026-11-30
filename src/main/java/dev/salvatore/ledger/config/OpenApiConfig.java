package dev.salvatore.ledger.config;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.info.Info;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import org.springframework.context.annotation.Configuration;

/**
 * Global OpenAPI description. Every operation requires the bearer token unless it opts out with an empty
 * security requirement (the auth endpoints do).
 */
@Configuration
@OpenAPIDefinition(
        info = @Info(
                title = "ledger-api",
                version = "v1",
                description = """
                        Double-entry ledger with orders, idempotent payments and reversals.

                        Amounts are integers in minor units (e.g. cents), never floating point. Errors follow \
                        RFC 7807 (application/problem+json). Log in with POST /api/v1/auth/login and send the \
                        returned token as "Authorization: Bearer <token>". A resource that belongs to someone \
                        else is reported as 404, exactly like one that does not exist."""),
        security = @SecurityRequirement(name = OpenApiConfig.BEARER))
@SecurityScheme(
        name = OpenApiConfig.BEARER,
        type = SecuritySchemeType.HTTP,
        scheme = "bearer",
        bearerFormat = "JWT",
        description = "Access token returned by POST /api/v1/auth/login")
public class OpenApiConfig {

    public static final String BEARER = "bearerAuth";
}