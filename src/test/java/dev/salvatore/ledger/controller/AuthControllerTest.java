package dev.salvatore.ledger.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.salvatore.ledger.domain.exception.InvalidCredentialsException;
import dev.salvatore.ledger.domain.exception.UsernameAlreadyTakenException;
import dev.salvatore.ledger.domain.user.Role;
import dev.salvatore.ledger.domain.user.User;
import dev.salvatore.ledger.security.SecurityConfig;
import dev.salvatore.ledger.service.AuthService;
import dev.salvatore.ledger.service.JwtService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** No authentication here on purpose: the auth endpoints must be reachable without a token. */
@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, NoopJwtDecoderConfig.class})
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AuthService authService;

    private static String credentials(String username, String password) {
        return """
                {"username":"%s","password":"%s"}""".formatted(username, password);
    }

    @Test
    void registerReturns201WithoutExposingThePassword() throws Exception {
        UUID id = UUID.randomUUID();
        User user = mock(User.class);
        when(user.getId()).thenReturn(id);
        when(user.getUsername()).thenReturn("alice");
        when(user.getRole()).thenReturn(Role.USER);
        when(authService.register("alice", "s3cretpass")).thenReturn(user);

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("alice", "s3cretpass")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.username").value("alice"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void registerRejectsAnInvalidUsername() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("a!", "s3cretpass")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:validation-failed"));

        verifyNoInteractions(authService);
    }

    @Test
    void registerRejectsAShortPassword() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("alice", "short")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"));

        verifyNoInteractions(authService);
    }

    @Test
    void registerMapsATakenUsernameTo409() throws Exception {
        when(authService.register("alice", "s3cretpass")).thenThrow(new UsernameAlreadyTakenException());

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("alice", "s3cretpass")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:username-already-taken"));
    }

    @Test
    void loginReturnsABearerToken() throws Exception {
        when(authService.login("alice", "s3cretpass")).thenReturn(new JwtService.AccessToken("the-token", 3600));

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("alice", "s3cretpass")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("the-token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresInSeconds").value(3600));
    }

    @Test
    void loginMapsBadCredentialsTo401() throws Exception {
        when(authService.login("alice", "wrong-password")).thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials("alice", "wrong-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:invalid-credentials"));
    }
}