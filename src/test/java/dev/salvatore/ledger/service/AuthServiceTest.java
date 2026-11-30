package dev.salvatore.ledger.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.salvatore.ledger.domain.exception.InvalidCredentialsException;
import dev.salvatore.ledger.domain.exception.InvalidRequestException;
import dev.salvatore.ledger.domain.exception.UsernameAlreadyTakenException;
import dev.salvatore.ledger.domain.user.Role;
import dev.salvatore.ledger.domain.user.User;
import dev.salvatore.ledger.repository.UserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private JwtService jwtService;

    private final PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, encoder, jwtService);
    }

    @Test
    void registerStoresAHashedPasswordWithTheUserRole() {
        when(userRepository.existsByUsername("alice")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User user = authService.register("  Alice ", "s3cretpass");

        assertThat(user.getUsername()).isEqualTo("alice");
        assertThat(user.getRole()).isEqualTo(Role.USER);
        assertThat(user.getPasswordHash()).isNotEqualTo("s3cretpass");
        assertThat(encoder.matches("s3cretpass", user.getPasswordHash())).isTrue();
    }

    @Test
    void registerRejectsATakenUsername() {
        when(userRepository.existsByUsername("alice")).thenReturn(true);

        assertThatThrownBy(() -> authService.register("alice", "s3cretpass"))
                .isInstanceOf(UsernameAlreadyTakenException.class);
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void registerMapsALostRaceOnTheUniqueConstraint() {
        when(userRepository.existsByUsername("alice")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenThrow(new DataIntegrityViolationException("dup"));

        assertThatThrownBy(() -> authService.register("alice", "s3cretpass"))
                .isInstanceOf(UsernameAlreadyTakenException.class);
    }

    @Test
    void registerRejectsAPasswordLongerThan72Bytes() {
        String tooLong = "\u00e9".repeat(37); // 37 characters, 74 bytes in UTF-8

        assertThatThrownBy(() -> authService.register("alice", tooLong))
                .isInstanceOf(InvalidRequestException.class);
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void loginIssuesATokenForValidCredentials() {
        User user = User.create("alice", encoder.encode("s3cretpass"), Role.USER);
        JwtService.AccessToken token = new JwtService.AccessToken("tok", 3600);
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));
        when(jwtService.issueToken(user)).thenReturn(token);

        assertThat(authService.login("Alice", "s3cretpass")).isSameAs(token);
    }

    @Test
    void loginRejectsAWrongPassword() {
        User user = User.create("alice", encoder.encode("s3cretpass"), Role.USER);
        when(userRepository.findByUsername("alice")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login("alice", "wrong-password"))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(jwtService, never()).issueToken(any());
    }

    @Test
    void loginRejectsAnUnknownUserWithTheSameError() {
        when(userRepository.findByUsername("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login("ghost", "whatever-password"))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(jwtService, never()).issueToken(any());
    }
}