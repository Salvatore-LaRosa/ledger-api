package dev.salvatore.ledger.controller;

import dev.salvatore.ledger.controller.docs.BadRequestResponse;
import dev.salvatore.ledger.controller.docs.ConflictResponse;
import dev.salvatore.ledger.dto.LoginRequest;
import dev.salvatore.ledger.dto.RegisterRequest;
import dev.salvatore.ledger.dto.TokenResponse;
import dev.salvatore.ledger.dto.UserResponse;
import dev.salvatore.ledger.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public endpoints: the empty security requirements override the global bearer requirement. */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication", description = "Register and obtain an access token")
@SecurityRequirements
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @Operation(summary = "Register", description = "Creates a user with the USER role. Usernames are case-insensitive.")
    @ApiResponse(responseCode = "201", description = "User created",
            content = @Content(schema = @Schema(implementation = UserResponse.class)))
    @BadRequestResponse
    @ConflictResponse
    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(UserResponse.from(authService.register(request.username(), request.password())));
    }

    @Operation(summary = "Log in", description = "Returns a signed bearer token valid for one hour.")
    @ApiResponse(responseCode = "401", description = "Wrong username or password (the two cases are indistinguishable)",
            content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
                    schema = @Schema(implementation = ProblemDetail.class)))
    @BadRequestResponse
    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return TokenResponse.from(authService.login(request.username(), request.password()));
    }
}