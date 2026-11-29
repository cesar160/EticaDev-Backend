package com.eticadev.content;

import com.eticadev.content.dto.RulesResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** getLearningRules: ruta publica, reglas versionadas en servidor. */
@RestController
@RequestMapping("/api/v1/app")
public class RulesController {

    private final RulesService service;

    public RulesController(RulesService service) {
        this.service = service;
    }

    @Operation(operationId = "getLearningRules")
    @GetMapping("/rules")
    public RulesResponse rules() {
        return service.rules();
    }
}
