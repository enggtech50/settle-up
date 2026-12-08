package com.techengg.settleup.common.utility.currency;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Deterministic proportional allocation of an integer amount (largest-remainder / Hamilton method).
 *
 * <p>Each key receives floor(total * weight / sumWeights). The leftover minor units (always fewer than the number
 * of keys) are handed out one at a time to the keys with the largest fractional remainder; ties are broken by the
 * key's natural (lexicographic) order. The result always sums exactly to {@code total}.
 */
public final class Allocation {

  private Allocation() {
  }

  public record Weighted(String key, long weight) {
    public Weighted {
      Objects.requireNonNull(key, "key");
      if (weight < 0) {
        throw new IllegalArgumentException("weight must be >= 0");
      }
    }
  }

  public record Share(String key, long amount) {
  }

  public static List<Share> allocate(long total, List<Weighted> weights) {
    if (total < 0) {
      throw new IllegalArgumentException("total must be >= 0");
    }
    if (weights.isEmpty()) {
      throw new IllegalArgumentException("at least one weight is required");
    }
    BigInteger sum = BigInteger.ZERO;
    for (Weighted w : weights) {
      sum = sum.add(BigInteger.valueOf(w.weight()));
    }
    if (sum.signum() == 0) {
      throw new IllegalArgumentException("sum of weights must be > 0");
    }
    BigInteger bigTotal = BigInteger.valueOf(total);
    record Part(String key, long base, BigInteger remainder, int index) {
    }
    List<Part> parts = new ArrayList<>(weights.size());
    long allocated = 0;
    for (int i = 0; i < weights.size(); i++) {
      Weighted w = weights.get(i);
      BigInteger[] qr = bigTotal.multiply(BigInteger.valueOf(w.weight())).divideAndRemainder(sum);
      long base = qr[0].longValueExact();
      allocated += base;
      parts.add(new Part(w.key(), base, qr[1], i));
    }
    long leftover = total - allocated;
    List<Part> order = new ArrayList<>(parts);
    order.sort(Comparator.comparing(Part::remainder, Comparator.reverseOrder()).thenComparing(Part::key));
    long[] extra = new long[parts.size()];
    for (int i = 0; i < leftover; i++) {
      extra[order.get(i).index()]++;
    }
    List<Share> shares = new ArrayList<>(parts.size());
    for (Part p : parts) {
      shares.add(new Share(p.key(), p.base() + extra[p.index()]));
    }
    return shares;
  }
}
