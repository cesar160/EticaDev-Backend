package com.eticadev.auth;

import com.eticadev.auth.dto.AuthResponse;
import com.eticadev.auth.dto.LoginRequest;
import com.eticadev.auth.dto.RefreshRequest;
import com.eticadev.auth.dto.RegisterRequest;
import com.eticadev.auth.dto.UserResponse;
import com.eticadev.common.ApiException;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Operaciones registerUser, login, refreshSession y logout del contrato /api/v1. */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService service;
    private final AcademicDemoAccess demoAccess;

    public AuthController(AuthService service, AcademicDemoAccess demoAccess) {
        this.service = service;
        this.demoAccess = demoAccess;
    }

    @Operation(operationId = "registerUser")
    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request,
            @RequestHeader(value = "X-Demo-Access-Code", required = false) String accessCode) {
        demoAccess.exigir(accessCode);
        return ResponseEntity.status(HttpStatus.CREATED).body(service.register(request));
    }

    @Operation(operationId = "login")
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request,
                              @RequestHeader(value = "X-Client-Platform", required = false) String plataforma,
                              @RequestHeader(value = "User-Agent", required = false) String userAgent) {
        return service.login(request, plataforma, userAgent);
    }

    @Operation(operationId = "refreshSession")
    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return service.refresh(request.refreshToken());
    }

    @Operation(operationId = "logout")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@AuthenticationPrincipal Jwt jwt) {
        if (jwt == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Sesión inválida.");
        }
        String sid = jwt.getClaimAsString("sid");
        UUID sessionId;
        try {
            sessionId = UUID.fromString(sid);
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Sesión inválida.");
        }
        service.logout(sessionId);
        return ResponseEntity.noContent().build();
    }
}
