package com.techengg.settleup.security.store;

import com.techengg.settleup.common.utility.mongo.IndexDefinitions;
import org.bson.Document;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

@Component
public class MongoIdempotencyStore implements IdempotencyStore, IndexDefinitions {

  static final String COLLECTION = "idempotency_records";
  /** Responses are replayable for 24h. A stuck IN_PROGRESS reservation is released after 2 minutes. */
  static final Duration RETENTION = Duration.ofHours(24);
  static final Duration STALE_IN_PROGRESS = Duration.ofMinutes(2);

  private final MongoTemplate mongo;
  private final Clock clock;

  MongoIdempotencyStore(MongoTemplate mongo, Clock clock) {
    this.mongo = mongo;
    this.clock = clock;
  }

  @Override
  public Reservation reserve(String recordId, String fingerprint) {
    Instant now = Instant.now(clock);
    Document doc = new Document("_id", recordId)
      .append("fingerprint", fingerprint)
      .append("state", "IN_PROGRESS")
      .append("createdAt", Date.from(now))
      .append("expiresAt", Date.from(now.plus(RETENTION)));
    try {
      mongo.insert(doc, COLLECTION);
      return new Reservation.Reserved();
    } catch (DuplicateKeyException e) {
      Document existing = mongo.findById(recordId, Document.class, COLLECTION);
      if (existing == null) {
        return reserve(recordId, fingerprint);
      }
      if (!fingerprint.equals(existing.getString("fingerprint"))) {
        return new Reservation.Mismatch();
      }
      if ("COMPLETED".equals(existing.getString("state"))) {
        return new Reservation.Completed(existing.getInteger("status"), existing.getString("contentType"),
          existing.getString("body"));
      }
      Date created = existing.getDate("createdAt");
      if (created != null && created.toInstant().plus(STALE_IN_PROGRESS).isBefore(now)) {
        mongo.remove(Query.query(Criteria.where("_id").is(recordId).and("state").is("IN_PROGRESS")), COLLECTION);
        return reserve(recordId, fingerprint);
      }
      return new Reservation.InProgress();
    }
  }

  @Override
  public void complete(String recordId, int status, String contentType, String body) {
    mongo.updateFirst(Query.query(Criteria.where("_id").is(recordId)),
      new Update().set("state", "COMPLETED").set("status", status).set("contentType", contentType)
        .set("body", body), COLLECTION);
  }

  @Override
  public void release(String recordId) {
    mongo.remove(Query.query(Criteria.where("_id").is(recordId).and("state").is("IN_PROGRESS")), COLLECTION);
  }

  @Override
  public List<CollectionIndex> indexes() {
    return List.of(new CollectionIndex(COLLECTION,
      new Index().on("expiresAt", Sort.Direction.ASC).expire(Duration.ZERO).named("ttl_expiresAt")));
  }
}
