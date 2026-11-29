package com.eticadev.privacy;

import com.eticadev.common.ApiException;
import com.eticadev.privacy.dto.PrivacyDtos.ConsentList;
import com.eticadev.privacy.dto.PrivacyDtos.ConsentStatus;
import com.eticadev.privacy.dto.PrivacyDtos.PrivacyRecord;
import com.eticadev.privacy.dto.PrivacyDtos.PrivacyRecordList;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Constancias minimizadas. No se inventan finalidades de marketing ni consentimientos. */
@Service
public class PrivacyService {

    private final JdbcTemplate jdbc;

    public PrivacyService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public PrivacyRecordList records(UUID usuarioId, int limite) {
        List<PrivacyRecord> items = new ArrayList<>();
        for (Map<String, Object> fila : jdbc.queryForList("""
                SELECT id, documento_version_id, finalidad, tipo_evento, fecha_evento
                FROM registros_privacidad WHERE usuario_id = ?
                ORDER BY fecha_evento DESC LIMIT ?
                """, usuarioId, limite)) {
            String tipo = switch ((String) fila.get("tipo_evento")) {
                case "aviso_presentado" -> "NOTICE_PRESENTED";
                case "aviso_lectura_confirmada" -> "NOTICE_READ_ACKNOWLEDGED";
                case "consentimiento_otorgado" -> "CONSENT_GRANTED";
                case "consentimiento_rechazado" -> "CONSENT_REJECTED";
                case "consentimiento_revocado" -> "CONSENT_REVOKED";
                default -> "NOTICE_PRESENTED";
            };
            items.add(new PrivacyRecord((UUID) fila.get("id"), (UUID) fila.get("documento_version_id"),
                    tipo, (String) fila.get("finalidad"),
                    ((Timestamp) fila.get("fecha_evento")).toInstant()));
        }
        return new PrivacyRecordList(items, null);
    }

    /** En el MVP no hay finalidades opcionales publicadas: items=[] sin inventarlas. */
    public ConsentList consents() {
        return new ConsentList(List.of());
    }

    public ConsentStatus decidir(String purposeKey, boolean granted) {
        throw new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND",
                "La finalidad no está configurada en el Aviso de Privacidad.");
    }
}
