package dev.salvatore.ledger.service;

import dev.salvatore.ledger.domain.exception.InvalidCredentialsException;
import dev.salvatore.ledger.domain.exception.InvalidRequestException;
import dev.salvatore.ledger.domain.exception.UsernameAlreadyTakenException;
import dev.salvatore.ledger.domain.user.Role;
import dev.salvatore.ledger.domain.user.User;
import dev.salvatore.ledger.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

@Service
public class AuthService {

    /** BCrypt silently ignores (or rejects) anything beyond 72 bytes, so the limit is explicit. */
    private static final int MAX_PASSWORD_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    /** Compared against when the user does not exist, so that both login failures cost about the same time. */
    private final String dummyHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.dummyHash = passwordEncoder.encode("timing-equalization-password");
    }

    /** Registers a user with the USER role. */
    @Transactional
    public User register(String username, String rawPassword) {
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new InvalidRequestException("password must be at most " + MAX_PASSWORD_BYTES + " bytes when UTF-8 encoded");
        }
        String normalized = User.normalizeUsername(username);
        if (userRepository.existsByUsername(normalized)) {
            throw new UsernameAlreadyTakenException();
        }
        User user = User.create(normalized, passwordEncoder.encode(rawPassword), Role.USER);
        try {
            return userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Lost a race with a concurrent registration: the UNIQUE constraint is the real guarantee.
            throw new UsernameAlreadyTakenException();
        }
    }

    @Transactional(readOnly = true)
    public JwtService.AccessToken login(String username, String rawPassword) {
        Optional<User> user = userRepository.findByUsername(User.normalizeUsername(username));
        String hash = user.map(User::getPasswordHash).orElse(dummyHash);
        boolean matches = passwordEncoder.matches(rawPassword, hash);
        if (user.isEmpty() || !matches) {
            throw new InvalidCredentialsException();
        }
        return jwtService.issueToken(user.get());
    }
}