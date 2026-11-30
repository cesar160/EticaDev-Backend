package com.eticadev.users;

import com.eticadev.auth.dto.UserResponse;
import com.eticadev.common.JwtSupport;
import com.eticadev.users.dto.ChangePasswordRequest;
import com.eticadev.users.dto.UpdateNameRequest;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** getMyProfile, updateMyName y changeMyPassword del contrato /api/v1. */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService service;

    public UserController(UserService service) {
        this.service = service;
    }

    @Operation(operationId = "getMyProfile")
    @GetMapping("/me")
    public UserResponse perfil(@AuthenticationPrincipal Jwt jwt) {
        return service.perfil(JwtSupport.userId(jwt));
    }

    @Operation(operationId = "updateMyName")
    @PatchMapping("/me")
    public UserResponse cambiarNombre(@AuthenticationPrincipal Jwt jwt,
                                      @Valid @RequestBody UpdateNameRequest request) {
        return service.cambiarNombre(JwtSupport.userId(jwt), request);
    }

    @Operation(operationId = "changeMyPassword")
    @PutMapping("/me/password")
    public ResponseEntity<Void> cambiarPassword(@AuthenticationPrincipal Jwt jwt,
                                                @Valid @RequestBody ChangePasswordRequest request) {
        service.cambiarPassword(JwtSupport.userId(jwt), request);
        return ResponseEntity.noContent().build();
    }
}
