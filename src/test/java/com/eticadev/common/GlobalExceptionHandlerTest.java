package com.eticadev.common;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Contrato de errores: shape {code, message, requestId, details?} sin secretos ni trazas. */
class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new PruebaController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void apiExceptionSeTraduceAHttp409YRespetaRequestId() throws Exception {
        mockMvc.perform(get("/conflicto").header("X-Request-ID", "req-test-123"))
                .andExpect(status().isConflict())
                .andExpect(header().string("X-Request-ID", "req-test-123"))
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"))
                .andExpect(jsonPath("$.message").value("Conflicto de idempotencia."))
                .andExpect(jsonPath("$.requestId").value("req-test-123"));
    }

    @Test
    void validacionDevuelve400ConDetallePorCampo() throws Exception {
        mockMvc.perform(post("/validar").contentType("application/json").content("{\"email\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("email"))
                .andExpect(jsonPath("$.requestId").exists());
    }

    @Test
    void excepcionInesperadaNoFiltraDetallesInternos() throws Exception {
        mockMvc.perform(get("/crash"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("Ocurrió un error inesperado."));
    }

    @RestController
    static class PruebaController {

        @GetMapping("/conflicto")
        void conflicto() {
            throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", "Conflicto de idempotencia.");
        }

        @PostMapping("/validar")
        void validar(@Valid @RequestBody Solicitud solicitud) {
            // solo para disparar Bean Validation
        }

        @GetMapping("/crash")
        void crash() {
            throw new IllegalStateException("secreto-interno-no-debe-filtrarse");
        }
    }

    public static class Solicitud {
        @NotBlank
        public String email;
    }
}
