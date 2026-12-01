package dev.lncemnlo.ambag.money;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.lncemnlo.ambag.money.SettlementPlanner.Payment;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SettlementPlannerTest {

    @Test
    void oneDebtorPaysOneCreditor() {
        assertThat(SettlementPlanner.plan(Map.of(1L, 25_000L, 2L, -25_000L)))
                .containsExactly(new Payment(2L, 1L, 25_000L));
    }

    @Test
    void housemateExample() {
        // Ana paid ₱3,000 for electricity split 3 ways; Ben paid ₱900 for water split 3 ways.
        // Ana: +3000 − 1000 − 300 = +1700. Ben: +900 − 1000 − 300 = −400. Carl: −1000 − 300 = −1300.
        Map<Long, Long> balances = new LinkedHashMap<>();
        balances.put(1L, 170_000L);
        balances.put(2L, -40_000L);
        balances.put(3L, -130_000L);

        assertThat(SettlementPlanner.plan(balances))
                .containsExactly(new Payment(3L, 1L, 130_000L), new Payment(2L, 1L, 40_000L));
    }

    @Test
    void settledGroupsNeedNoPayments() {
        assertThat(SettlementPlanner.plan(Map.of(1L, 0L, 2L, 0L))).isEmpty();
        assertThat(SettlementPlanner.plan(Map.of())).isEmpty();
    }

    @Test
    void refusesBalancesThatDoNotAddUpToZero() {
        assertThatThrownBy(() -> SettlementPlanner.plan(Map.of(1L, 100L, 2L, -99L)))
                .hasMessageContaining("add up to 1");
    }

    @Test
    void alwaysSettlesEveryoneWithAtMostNMinusOnePayments() {
        Random random = new Random(7);
        for (int run = 0; run < 1_000; run++) {
            int people = 2 + random.nextInt(12);
            Map<Long, Long> balances = new HashMap<>();
            long sum = 0;
            for (long id = 1; id < people; id++) {
                long balance = random.nextLong(-500_000, 500_000);
                balances.put(id, balance);
                sum += balance;
            }
            balances.put((long) people, -sum);

            List<Payment> payments = SettlementPlanner.plan(balances);

            Map<Long, Long> after = new HashMap<>(balances);
            for (Payment p : payments) {
                assertThat(p.amountCentavos()).isPositive();
                after.merge(p.fromMemberId(), p.amountCentavos(), Long::sum);
                after.merge(p.toMemberId(), -p.amountCentavos(), Long::sum);
            }
            assertThat(after.values()).allMatch(v -> v == 0);
            long nonZero = balances.values().stream().filter(v -> v != 0).count();
            assertThat(payments.size()).isLessThanOrEqualTo((int) Math.max(0, nonZero - 1));
        }
    }
}
