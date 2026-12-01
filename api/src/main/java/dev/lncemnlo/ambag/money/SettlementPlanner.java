package dev.lncemnlo.ambag.money;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Turns net balances into suggested payments (FR-05). A positive balance means the group owes
 * that member; a negative balance means the member owes the group.
 *
 * <p>Greedy: the biggest debtor pays the biggest creditor as much as both allow. Each payment
 * settles at least one of the two, so n people with non-zero balances need at most n − 1
 * payments. Ties are broken by member id so the result is the same every time.
 */
public final class SettlementPlanner {

    public record Payment(long fromMemberId, long toMemberId, long amountCentavos) {}

    private SettlementPlanner() {}

    public static List<Payment> plan(Map<Long, Long> balances) {
        long total = balances.values().stream().mapToLong(Long::longValue).sum();
        if (total != 0) {
            throw new IllegalArgumentException("Balances must add up to zero, but add up to " + total);
        }

        List<long[]> debtors = new ArrayList<>(); // [memberId, amount owed]
        List<long[]> creditors = new ArrayList<>(); // [memberId, amount to receive]
        balances.forEach((id, balance) -> {
            if (balance < 0) debtors.add(new long[] {id, -balance});
            if (balance > 0) creditors.add(new long[] {id, balance});
        });
        Comparator<long[]> largestFirst =
                Comparator.<long[]>comparingLong(e -> -e[1]).thenComparingLong(e -> e[0]);

        List<Payment> payments = new ArrayList<>();
        while (!debtors.isEmpty()) {
            debtors.sort(largestFirst);
            creditors.sort(largestFirst);
            long[] debtor = debtors.getFirst();
            long[] creditor = creditors.getFirst();
            long amount = Math.min(debtor[1], creditor[1]);
            payments.add(new Payment(debtor[0], creditor[0], amount));
            debtor[1] -= amount;
            creditor[1] -= amount;
            if (debtor[1] == 0) debtors.removeFirst();
            if (creditor[1] == 0) creditors.removeFirst();
        }
        return payments;
    }
}
