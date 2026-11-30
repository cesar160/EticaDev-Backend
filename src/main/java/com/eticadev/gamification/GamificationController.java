package com.eticadev.gamification;

import com.eticadev.common.JwtSupport;
import com.eticadev.content.dto.HomeDtos.Badge;
import com.eticadev.content.dto.HomeDtos.EnergyStatus;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Energía, XP e insignias del OpenAPI v1. */
@RestController
@RequestMapping("/api/v1")
public class GamificationController {

    private final GamificationService service;

    public GamificationController(GamificationService service) {
        this.service = service;
    }

    @Operation(operationId = "getMyEnergy")
    @GetMapping("/users/me/energy")
    public EnergyStatus energy(@AuthenticationPrincipal Jwt jwt) {
        return service.energy(JwtSupport.userId(jwt));
    }

    @Operation(operationId = "listMyXpEvents")
    @GetMapping("/users/me/xp/events")
    public GamificationService.XpEventList xp(@AuthenticationPrincipal Jwt jwt,
                                              @RequestParam(defaultValue = "20") int limit) {
        return service.xpEvents(JwtSupport.userId(jwt), Math.max(1, Math.min(limit, 100)));
    }

    @Operation(operationId = "listBadges")
    @GetMapping("/badges")
    public GamificationService.BadgeList badges(@AuthenticationPrincipal Jwt jwt) {
        return service.badges(JwtSupport.userId(jwt));
    }

    @Operation(operationId = "getBadge")
    @GetMapping("/badges/{badgeId}")
    public Badge badge(@AuthenticationPrincipal Jwt jwt, @PathVariable String badgeId) {
        return service.badge(JwtSupport.userId(jwt), badgeId);
    }
}
