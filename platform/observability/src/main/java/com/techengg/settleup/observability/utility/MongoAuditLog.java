package com.techengg.settleup.observability.utility;

import com.techengg.settleup.common.utility.mongo.IndexDefinitions;
import com.techengg.settleup.observability.model.AuditEntry;
import org.bson.Document;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
class MongoAuditLog implements AuditLog, IndexDefinitions {

  static final String COLLECTION = "audit_events";

  private final MongoTemplate mongo;
  private final Clock clock;

  MongoAuditLog(MongoTemplate mongo, Clock clock) {
    this.mongo = mongo;
    this.clock = clock;
  }

  @Override
  public void record(String actorId, String action, String entityType, String entityId, String groupId,
                     Map<String, Object> details) {
    Document doc = new Document()
      .append("actorId", actorId)
      .append("action", action)
      .append("entityType", entityType)
      .append("entityId", entityId)
      .append("groupId", groupId)
      .append("details", details == null ? Map.of() : new LinkedHashMap<>(details))
      .append("at", Instant.now(clock));
    // Joins the surrounding MongoDB transaction when one is active.
    mongo.insert(doc, COLLECTION);
  }

  @Override
  public List<AuditEntry> findForEntity(String entityType, String entityId, int limit) {
    Query query = Query.query(Criteria.where("entityType").is(entityType).and("entityId").is(entityId))
      .with(Sort.by(Sort.Direction.DESC, "at")).limit(Math.min(limit, 200));
    return mongo.find(query, Document.class, COLLECTION).stream().map(MongoAuditLog::toEntry).toList();
  }

  @Override
  public void pseudonymizeActor(String actorId, String replacement) {
    mongo.updateMulti(Query.query(Criteria.where("actorId").is(actorId)),
      Update.update("actorId", replacement), COLLECTION);
  }

  @SuppressWarnings("unchecked")
  private static AuditEntry toEntry(Document d) {
    Object at = d.get("at");
    Instant instant = at instanceof java.util.Date date ? date.toInstant() : (Instant) at;
    return new AuditEntry(d.getObjectId("_id").toHexString(), d.getString("actorId"), d.getString("action"),
      d.getString("entityType"), d.getString("entityId"), d.getString("groupId"),
      (Map<String, Object>) d.get("details", Map.class), instant);
  }

  @Override
  public List<CollectionIndex> indexes() {
    return List.of(
      new CollectionIndex(COLLECTION, new Index().on("entityType", Sort.Direction.ASC)
        .on("entityId", Sort.Direction.ASC).on("at", Sort.Direction.DESC).named("entity_at")),
      new CollectionIndex(COLLECTION, new Index().on("actorId", Sort.Direction.ASC)
        .on("at", Sort.Direction.DESC).named("actor_at")));
  }
}
