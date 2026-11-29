package dev.salvatore.ledger.controller.docs;

import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Documents the 403 returned when the caller's role is not enough (the filter sends an empty body). */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@ApiResponse(responseCode = "403", description = "The caller's role is not allowed to do this (admins only)")
public @interface ForbiddenResponse {
}