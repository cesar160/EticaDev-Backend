package com.eticadev.games;

import com.eticadev.common.JwtSupport;
import com.eticadev.games.dto.GameDtos.GameActionRequest;
import com.eticadev.games.dto.GameDtos.GameOptions;
import com.eticadev.games.dto.GameDtos.GameSession;
import com.eticadev.games.dto.GameDtos.GameSessionList;
import com.eticadev.games.dto.GameDtos.GameStartRequest;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Juegos de repaso del OpenAPI v1. */
@RestController
@RequestMapping("/api/v1")
public class GameController {

    private final GameService service;

    public GameController(GameService service) {
        this.service = service;
    }

    @Operation(operationId = "getReviewGameOptions")
    @GetMapping("/games/options")
    public GameOptions options(@AuthenticationPrincipal Jwt jwt) {
        return service.options(JwtSupport.userId(jwt));
    }

    @Operation(operationId = "startReviewGame")
    @PostMapping("/games/sessions")
    public ResponseEntity<GameSession> start(@AuthenticationPrincipal Jwt jwt,
                                             @Valid @RequestBody GameStartRequest request,
                                             @RequestHeader("Idempotency-Key") String clave) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.start(JwtSupport.userId(jwt), request, clave));
    }

    @Operation(operationId = "getReviewGameSession")
    @GetMapping("/games/sessions/{sessionId}")
    public GameSession session(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
        return service.session(JwtSupport.userId(jwt), sessionId);
    }

    @Operation(operationId = "submitReviewGameAction")
    @PostMapping("/games/sessions/{sessionId}/actions")
    public GameSession action(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId,
                              @Valid @RequestBody GameActionRequest request,
                              @RequestHeader("Idempotency-Key") String clave) {
        return service.action(JwtSupport.userId(jwt), sessionId, request, clave);
    }

    @Operation(operationId = "abandonReviewGame")
    @PostMapping("/games/sessions/{sessionId}/abandon")
    public ResponseEntity<Void> abandon(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID sessionId) {
        service.abandon(JwtSupport.userId(jwt), sessionId);
        return ResponseEntity.noContent().build();
    }

    @Operation(operationId = "listMyReviewGameSessions")
    @GetMapping("/users/me/games/sessions")
    public GameSessionList sessions(@AuthenticationPrincipal Jwt jwt,
                                    @RequestParam(defaultValue = "20") int limit) {
        return service.sessions(JwtSupport.userId(jwt), Math.max(1, Math.min(limit, 100)));
    }
}
