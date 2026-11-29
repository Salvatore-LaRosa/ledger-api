package dev.salvatore.ledger.controller;

import dev.salvatore.ledger.security.SecurityConfig;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Same as {@link AuthenticatedAsUser}, but every request runs as an ADMIN. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import({SecurityConfig.class, NoopJwtDecoderConfig.class})
@WithMockUser(username = TestUsers.ADMIN_ID, roles = "ADMIN")
public @interface AuthenticatedAsAdmin {
}