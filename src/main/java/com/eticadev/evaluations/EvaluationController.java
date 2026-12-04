package com.eticadev.evaluations;

import com.eticadev.common.JwtSupport;
import com.eticadev.evaluations.dto.EvaluationDtos.AssessmentResult;
import com.eticadev.evaluations.dto.EvaluationDtos.AssessmentSession;
import com.eticadev.evaluations.dto.EvaluationDtos.AssessmentSubmission;
import com.eticadev.evaluations.dto.EvaluationDtos.AttemptList;
import com.eticadev.evaluations.dto.EvaluationDtos.AttemptSummary;
import com.eticadev.evaluations.dto.EvaluationDtos.HangmanReveal;
import com.eticadev.evaluations.dto.EvaluationDtos.HangmanRevealRequest;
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

/** Operaciones de evaluación del OpenAPI v1 (prefijo /api/v1). */
@RestController
@RequestMapping("/api/v1")
public class EvaluationController {

    private final EvaluationService service;

    public EvaluationController(EvaluationService service) {
        this.service = service;
    }

    @Operation(operationId = "prepareLessonAssessment")
    @PostMapping("/lessons/{lessonId}/assessment-session")
    public ResponseEntity<AssessmentSession> prepareLesson(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID lessonId,
            @RequestHeader("Idempotency-Key") String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.prepareLesson(JwtSupport.userId(jwt), lessonId, idempotencyKey));
    }

    @Operation(operationId = "prepareLevelChallenge")
    @PostMapping("/levels/{levelId}/challenge-session")
    public ResponseEntity<AssessmentSession> prepareChallenge(
            @AuthenticationPrincipal Jwt jwt, @PathVariable UUID levelId,
            @RequestHeader("Idempotency-Key") String idempotencyKey) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.prepareChallenge(JwtSupport.userId(jwt), levelId, idempotencyKey));
    }

    @Operation(operationId = "submitAssessment")
    @PostMapping("/evaluations/submit")
    public AssessmentResult submit(@AuthenticationPrincipal Jwt jwt,
                                   @Valid @RequestBody AssessmentSubmission submission,
                                   @RequestHeader("Idempotency-Key") String idempotencyKey) {
        return service.enviar(JwtSupport.userId(jwt), submission.assessmentToken(),
                submission.answers(), idempotencyKey);
    }

    @Operation(operationId = "revealHangmanLetter")
    @PostMapping("/evaluations/reveal")
    public HangmanReveal revelar(@AuthenticationPrincipal Jwt jwt,
                                 @RequestBody HangmanRevealRequest peticion) {
        return service.revelar(JwtSupport.userId(jwt), peticion.assessmentToken(), peticion.itemId(),
                peticion.guessedLetters());
    }

    @Operation(operationId = "listMyAttempts")
    @GetMapping("/evaluations/attempts")
    public AttemptList intentos(@AuthenticationPrincipal Jwt jwt,
                                @RequestParam(defaultValue = "20") int limit) {
        return service.intentos(JwtSupport.userId(jwt), Math.max(1, Math.min(limit, 100)));
    }

    @Operation(operationId = "getMyAttempt")
    @GetMapping("/evaluations/attempts/{attemptId}")
    public AttemptSummary intento(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID attemptId) {
        return service.intento(JwtSupport.userId(jwt), attemptId);
    }
}
