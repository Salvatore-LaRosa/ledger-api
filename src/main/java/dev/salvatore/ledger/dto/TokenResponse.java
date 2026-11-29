package dev.salvatore.ledger.dto;

import dev.salvatore.ledger.service.JwtService;

public record TokenResponse(String accessToken, String tokenType, long expiresInSeconds) {

    public static TokenResponse from(JwtService.AccessToken token) {
        return new TokenResponse(token.value(), "Bearer", token.expiresInSeconds());
    }
}