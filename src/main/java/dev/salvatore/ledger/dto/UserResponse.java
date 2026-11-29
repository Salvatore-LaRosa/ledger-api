package dev.salvatore.ledger.dto;

import dev.salvatore.ledger.domain.user.Role;
import dev.salvatore.ledger.domain.user.User;
import java.util.UUID;

public record UserResponse(UUID id, String username, Role role) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getRole());
    }
}