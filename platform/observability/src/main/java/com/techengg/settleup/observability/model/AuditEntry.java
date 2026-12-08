package com.techengg.settleup.observability.model;

import java.time.Instant;
import java.util.Map;

/**
 * One immutable audit record. {@code details} must not contain secrets (passwords, tokens) and should hold only
 * what is needed to explain the change (e.g. before/after amounts for a financial edit).
 */
public record AuditEntry(
  String id,
  String actorId,
  String action,
  String entityType,
  String entityId,
  String groupId,
  Map<String, Object> details,
  Instant at) {
}
