package com.techengg.settleup.observability.utility;

import com.techengg.settleup.observability.model.AuditEntry;

import java.util.List;
import java.util.Map;

/** Append-only audit trail for security-sensitive and financial actions (collection {@code audit_events}). */
public interface AuditLog {

  void record(String actorId, String action, String entityType, String entityId, String groupId,
              Map<String, Object> details);

  List<AuditEntry> findForEntity(String entityType, String entityId, int limit);

  /** Replaces the actor id with a tombstone value for a deleted account (keeps the trail, drops the link). */
  void pseudonymizeActor(String actorId, String replacement);
}
