package dev.salvatore.ledger.repository;

import dev.salvatore.ledger.domain.user.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    /** Expects an already normalized username, see {@link User#normalizeUsername}. */
    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);
}