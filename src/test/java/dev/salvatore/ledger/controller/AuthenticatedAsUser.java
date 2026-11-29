package dev.salvatore.ledger.controller;

import dev.salvatore.ledger.security.SecurityConfig;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Loads the real security rules in a controller slice test and runs every request as a plain USER. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Import({SecurityConfig.class, NoopJwtDecoderConfig.class})
@WithMockUser(username = TestUsers.USER_ID, roles = "USER")
public @interface AuthenticatedAsUser {
}