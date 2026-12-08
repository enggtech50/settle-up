package com.techengg.settleup.common.utility.currency;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AllocationTest {

  private static List<Allocation.Weighted> equal(String... keys) {
    List<Allocation.Weighted> w = new ArrayList<>();
    for (String k : keys) {
      w.add(new Allocation.Weighted(k, 1));
    }
    return w;
  }

  @Test
  void splitsEvenlyWhenDivisible() {
    assertThat(Allocation.allocate(500_000, equal("a", "b")))
      .containsExactly(new Allocation.Share("a", 250_000), new Allocation.Share("b", 250_000));
  }

  @Test
  void remainderGoesToLowestKeysDeterministically() {
    // ₹100.00 / 3 = 3333.33… paise → 3334, 3333, 3333
    assertThat(Allocation.allocate(10_000, equal("c", "a", "b")))
      .containsExactly(new Allocation.Share("c", 3333), new Allocation.Share("a", 3334),
        new Allocation.Share("b", 3333));
  }

  @Test
  void resultIndependentOfInputOrder() {
    List<Allocation.Weighted> w = new ArrayList<>(List.of(new Allocation.Weighted("x", 3),
      new Allocation.Weighted("y", 5), new Allocation.Weighted("z", 7)));
    var first = Allocation.allocate(1_001, w);
    Collections.reverse(w);
    var second = Allocation.allocate(1_001, w);
    assertThat(second).containsExactlyInAnyOrderElementsOf(first);
  }

  @Test
  void alwaysSumsExactlyForRandomInputs() {
    Random random = new Random(42);
    for (int i = 0; i < 5_000; i++) {
      long total = random.nextLong(0, 10_000_000_000L);
      int n = random.nextInt(1, 20);
      List<Allocation.Weighted> w = new ArrayList<>();
      for (int k = 0; k < n; k++) {
        w.add(new Allocation.Weighted("u" + k, random.nextInt(0, 10_000) + (k == 0 ? 1 : 0)));
      }
      long sum = Allocation.allocate(total, w).stream().mapToLong(Allocation.Share::amount).sum();
      assertThat(sum).isEqualTo(total);
    }
  }

  @Test
  void rejectsInvalidInput() {
    assertThatThrownBy(() -> Allocation.allocate(-1, equal("a"))).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Allocation.allocate(10, List.of())).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Allocation.allocate(10, List.of(new Allocation.Weighted("a", 0))))
      .isInstanceOf(IllegalArgumentException.class);
  }
}
