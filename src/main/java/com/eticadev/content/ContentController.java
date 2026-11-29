package com.eticadev.content;

import com.eticadev.common.JwtSupport;
import com.eticadev.content.dto.CatalogDtos.LevelDetail;
import com.eticadev.content.dto.CatalogDtos.LevelList;
import com.eticadev.content.dto.HomeDtos.HomeResponse;
import com.eticadev.content.dto.LessonDtos.LessonDetail;
import com.eticadev.content.dto.ProgressOverviewResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Home, catálogo de niveles/lecciones y progreso propio del OpenAPI v1. */
@RestController
@RequestMapping("/api/v1")
public class ContentController {

    private final ContentService service;

    public ContentController(ContentService service) {
        this.service = service;
    }

    @Operation(operationId = "getHome")
    @GetMapping("/home")
    public HomeResponse home(@AuthenticationPrincipal Jwt jwt) {
        return service.home(JwtSupport.userId(jwt));
    }

    @Operation(operationId = "listLevels")
    @GetMapping("/levels")
    public LevelList levels(@AuthenticationPrincipal Jwt jwt) {
        return service.listLevels(JwtSupport.userId(jwt));
    }

    @Operation(operationId = "getLevelDetail")
    @GetMapping("/levels/{levelId}")
    public LevelDetail level(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID levelId) {
        return service.levelDetail(JwtSupport.userId(jwt), levelId);
    }

    @Operation(operationId = "getLesson")
    @GetMapping("/lessons/{lessonId}")
    public LessonDetail lesson(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID lessonId) {
        return service.lessonDetail(JwtSupport.userId(jwt), lessonId);
    }

    @Operation(operationId = "getMyProgress")
    @GetMapping("/users/me/progress")
    public ProgressOverviewResponse progress(@AuthenticationPrincipal Jwt jwt) {
        return service.progress(JwtSupport.userId(jwt));
    }
}
