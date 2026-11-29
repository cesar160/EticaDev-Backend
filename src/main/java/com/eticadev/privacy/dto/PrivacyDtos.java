package com.eticadev.privacy.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** DTOs de privacidad, consentimientos y derechos ARCO del OpenAPI v1. */
public final class PrivacyDtos {

    private PrivacyDtos() {
    }

    public record PrivacyRecord(UUID id, UUID documentVersionId, String type, String purposeKey,
                                Instant occurredAt) {
    }

    public record PrivacyRecordList(List<PrivacyRecord> items, String nextCursor) {
    }

    public record ConsentStatus(String purposeKey, String description, boolean mandatory, boolean granted,
                                Instant updatedAt) {
    }

    public record ConsentList(List<ConsentStatus> items) {
    }

    public record ConsentDecisionRequest(boolean granted) {
    }

    public record ArcoRequestCreate(String right, String reasonCode) {
    }

    public record ArcoReceipt(UUID requestId, UUID folio, String right, String status, Instant receivedAt,
                              Instant responseDueAt, Instant executionDueAt, Instant completedAt,
                              String resolutionCode) {
    }

    public record ArcoList(List<ArcoReceipt> items, String nextCursor) {
    }

    public record DeletionRequest(String currentPassword, boolean acknowledgedConsequences) {
    }

    public record DeletionReceipt(UUID requestId, UUID folio, String status, Instant receivedAt,
                                  String message, String trackingInstructions) {
    }
}
