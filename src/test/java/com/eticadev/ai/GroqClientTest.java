package com.eticadev.ai;

import com.eticadev.ai.client.GroqClient;
import com.eticadev.ai.config.GroqProperties;
import com.eticadev.ai.exception.AiGenerationException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.HashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GroqClientTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockRestServiceServer server;
    private GroqClient groqClient;
    private JsonNode dummySchema;

    @BeforeEach
    void setUp() throws Exception {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.groq.com/openai/v1");
        server = MockRestServiceServer.bindTo(builder).build();
        GroqProperties props = new GroqProperties(
                "test-groq-key",
                "https://api.groq.com/openai/v1",
                "openai/gpt-oss-20b",
                5,
                1
        );
        groqClient = new GroqClient(builder.build(), props, objectMapper);
        dummySchema = objectMapper.readTree("{\"type\":\"object\",\"properties\":{},\"additionalProperties\":false}");
    }

    @Test
    void devuelveJsonParseadoCuandoGroqResponde200() {
        String groqResponse = """
                {
                  "choices": [
                    {
                      "message": {
                        "content": "{\\"questions\\":[{\\"prompt\\":\\"¿Qué es ética?\\",\\"options\\":[\\"A\\",\\"B\\",\\"C\\",\\"D\\"],\\"correctIndex\\":0,\\"explanation\\":\\"Base\\"}]}"
                      }
                    }
                  ]
                }
                """;

        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-groq-key"))
                .andRespond(withSuccess(groqResponse, MediaType.APPLICATION_JSON));

        JsonNode result = groqClient.sendChatCompletion("sys", "usr", "quiz_draft_v1", dummySchema);

        assertThat(result.path("questions")).hasSize(1);
        assertThat(result.path("questions").get(0).path("correctIndex").asInt()).isZero();
        server.verify();
    }

    @Test
    void cuerpoEnviadoAGroqNoContieneDatosPersonales() throws Exception {
        String okBody = """
                {"choices":[{"message":{"content":"{\\"terms\\":[]}"}}]}
                """;

        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
                .andExpect(request -> {
                    String cuerpo = ((org.springframework.mock.http.client.MockClientHttpRequest) request).getBodyAsString();
                    JsonNode json = objectMapper.readTree(cuerpo);
                    Set<String> claves = new HashSet<>();
                    json.fieldNames().forEachRemaining(claves::add);
                    assertThat(claves).containsExactlyInAnyOrder(
                            "model", "temperature", "messages", "response_format");
                })
                .andRespond(withSuccess(okBody, MediaType.APPLICATION_JSON));

        groqClient.sendChatCompletion("sys", "usr", "quiz_draft_v1", dummySchema);
        server.verify();
    }

    @Test
    void lanzaExcepcionSiFaltaApiKeySinHacerLlamadaHttp() {
        GroqProperties emptyProps = new GroqProperties("", "https://api.groq.com/openai/v1", "openai/gpt-oss-20b", 5, 1);
        GroqClient clientSinClave = new GroqClient(RestClient.create(), emptyProps, objectMapper);

        assertThatThrownBy(() -> clientSinClave.sendChatCompletion("sys", "usr", "quiz_draft_v1", dummySchema))
                .isInstanceOf(AiGenerationException.class)
                .hasMessageContaining("GROQ_API_KEY");
    }

    @Test
    void noReintentaEnError400BadRequest() {
        server.expect(times(1), requestTo("https://api.groq.com/openai/v1/chat/completions"))
                .andRespond(withStatus(HttpStatus.BAD_REQUEST));

        assertThatThrownBy(() -> groqClient.sendChatCompletion("sys", "usr", "quiz_draft_v1", dummySchema))
                .isInstanceOf(AiGenerationException.class)
                .hasMessageContaining("400");

        server.verify();
    }

    @Test
    void reintentaEn429YRecuperaSiSiguienteRespuestaEs200() {
        String okBody = """
                {"choices":[{"message":{"content":"{\\"terms\\":[]}"}}]}
                """;
        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.RETRY_AFTER, "0");

        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).headers(headers));
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
                .andRespond(withSuccess(okBody, MediaType.APPLICATION_JSON));

        JsonNode result = groqClient.sendChatCompletion("sys", "usr", "terms_draft_v1", dummySchema);
        assertThat(result.has("terms")).isTrue();
        server.verify();
    }

    @Test
    void lanzaExcepcionTrasAgotarReintentosEn500() {
        server.expect(times(2), requestTo("https://api.groq.com/openai/v1/chat/completions"))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> groqClient.sendChatCompletion("sys", "usr", "quiz_draft_v1", dummySchema))
                .isInstanceOf(AiGenerationException.class);

        server.verify();
    }

    @Test
    void lanzaExcepcionCuandoContenidoNoEsJsonValido() {
        String invalidContentResponse = """
                {"choices":[{"message":{"content":"esto no es json"}}]}
                """;
        server.expect(requestTo("https://api.groq.com/openai/v1/chat/completions"))
                .andRespond(withSuccess(invalidContentResponse, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> groqClient.sendChatCompletion("sys", "usr", "quiz_draft_v1", dummySchema))
                .isInstanceOf(AiGenerationException.class)
                .hasMessageContaining("JSON inválido");

        server.verify();
    }
}
