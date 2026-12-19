package dev.lncemnlo.ambag.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class SplitCalculatorTest {

    @Test
    void splitsEvenAmountsEqually() {
        assertThat(SplitCalculator.splitEqually(90_000, List.of(1L, 2L, 3L)))
                .containsExactly(Map.entry(1L, 30_000L), Map.entry(2L, 30_000L), Map.entry(3L, 30_000L));
    }

    @Test
    void givesLeftoverCentavosToTheFirstMembers() {
        // ₱100.00 among 3: 33.34, 33.33, 33.33
        assertThat(SplitCalculator.splitEqually(10_000, List.of(7L, 3L, 5L)))
                .containsExactly(Map.entry(7L, 3_334L), Map.entry(3L, 3_333L), Map.entry(5L, 3_333L));
    }

    @Test
    void handlesAmountsSmallerThanTheGroup() {
        assertThat(SplitCalculator.splitEqually(2, List.of(1L, 2L, 3L)).values()).containsExactly(1L, 1L, 0L);
    }

    @Test
    void sharesAlwaysAddUpToTheAmount() {
        Random random = new Random(42);
        for (int run = 0; run < 2_000; run++) {
            long amount = 1 + random.nextLong(SplitCalculator.MAX_AMOUNT_CENTAVOS);
            int people = 1 + random.nextInt(25);
            List<Long> members = LongStream.rangeClosed(1, people).boxed().toList();

            Map<Long, Long> shares = SplitCalculator.splitEqually(amount, members);

            assertThat(shares.values().stream().mapToLong(Long::longValue).sum()).isEqualTo(amount);
            long min = shares.values().stream().mapToLong(Long::longValue).min().orElseThrow();
            long max = shares.values().stream().mapToLong(Long::longValue).max().orElseThrow();
            assertThat(max - min).isLessThanOrEqualTo(1);
        }
    }

    @Test
    void splitsByWeight() {
        // The bigger room pays double: 5,000.00 + 2,500.00 + 2,500.00.
        assertThat(SplitCalculator.splitByWeight(1_000_000, weights(2, 1, 1)).values())
                .containsExactly(500_000L, 250_000L, 250_000L);
    }

    @Test
    void weightedLeftoverGoesToWhoeverLostTheMostToRounding() {
        // 100 centavos at 1:2 is 33.33 and 66.67, so the second person gets the leftover centavo.
        assertThat(SplitCalculator.splitByWeight(100, weights(1, 2)).values()).containsExactly(33L, 67L);
    }

    @Test
    void weightedSharesAddUpAndStayWithinACentavoOfExact() {
        Random random = new Random(7);
        for (int run = 0; run < 2_000; run++) {
            long amount = 1 + random.nextLong(SplitCalculator.MAX_AMOUNT_CENTAVOS);
            long[] w = random.longs(1 + random.nextInt(25), 1, SplitCalculator.MAX_WEIGHT + 1).toArray();
            Map<Long, Long> weights = weights(w);
            long total = LongStream.of(w).sum();

            Map<Long, Long> shares = SplitCalculator.splitByWeight(amount, weights);

            assertThat(shares.values().stream().mapToLong(Long::longValue).sum()).isEqualTo(amount);
            shares.forEach((id, share) ->
                    assertThat(Math.abs(share * total - amount * weights.get(id))).isLessThan(total));
        }
    }

    @Test
    void equalWeightsMatchAnEqualSplit() {
        assertThat(SplitCalculator.splitByWeight(10_001, weights(3, 3, 3)))
                .isEqualTo(SplitCalculator.splitEqually(10_001, List.of(1L, 2L, 3L)));
    }

    private static Map<Long, Long> weights(long... values) {
        Map<Long, Long> weights = new LinkedHashMap<>();
        for (long value : values) {
            weights.put(weights.size() + 1L, value);
        }
        return weights;
    }

    @Test
    void rejectsInvalidSplits() {
        assertThatThrownBy(() -> SplitCalculator.splitByWeight(100, weights(1, 0)))
                .hasMessage("Shares must be between 1 and 100");
        assertThatThrownBy(() -> SplitCalculator.splitByWeight(100, weights(101)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SplitCalculator.splitByWeight(100, Map.of()))
                .hasMessage("Choose at least one person to split with");
        assertThatThrownBy(() -> SplitCalculator.splitEqually(0, List.of(1L)))
                .hasMessageContaining("between ₱0.01");
        assertThatThrownBy(() -> SplitCalculator.splitEqually(SplitCalculator.MAX_AMOUNT_CENTAVOS + 1, List.of(1L)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SplitCalculator.splitEqually(100, List.of()))
                .hasMessage("Choose at least one person to split with");
        assertThatThrownBy(() -> SplitCalculator.splitEqually(100, List.of(1L, 1L)))
                .hasMessage("Each person can only be in a split once");
    }
}
