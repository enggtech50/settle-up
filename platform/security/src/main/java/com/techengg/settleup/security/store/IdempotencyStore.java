package com.techengg.settleup.security.store;

/** Persistence for idempotency reservations and stored responses (collection {@code idempotency_records}). */
public interface IdempotencyStore {

  sealed interface Reservation {
    record Reserved() implements Reservation {
    }

    record InProgress() implements Reservation {
    }

    record Mismatch() implements Reservation {
    }

    record Completed(int status, String contentType, String body) implements Reservation {
    }
  }

  Reservation reserve(String recordId, String fingerprint);

  void complete(String recordId, int status, String contentType, String body);

  void release(String recordId);
}
