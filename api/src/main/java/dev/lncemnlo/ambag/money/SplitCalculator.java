package dev.lncemnlo.ambag.money;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Splits an amount in centavos between members (FR-03). Pure logic, no database. */
public final class SplitCalculator {

    public static final long MAX_AMOUNT_CENTAVOS = 1_000_000_000L; // ₱10,000,000.00
    public static final long MAX_WEIGHT = 100;

    private SplitCalculator() {}

    /**
     * Equal split. Each member gets {@code amount / n}; the leftover {@code amount % n} centavos go
     * one each to the first members in the given order, so the shares always add up exactly.
     *
     * @param amountCentavos 1 to {@link #MAX_AMOUNT_CENTAVOS}
     * @param memberIds distinct member ids, in a stable order (e.g. by id)
     * @return member id → share in centavos, in the same order
     */
    public static Map<Long, Long> splitEqually(long amountCentavos, List<Long> memberIds) {
        checkAmount(amountCentavos);
        if (memberIds.isEmpty()) {
            throw new IllegalArgumentException("Choose at least one person to split with");
        }
        if (memberIds.stream().distinct().count() != memberIds.size()) {
            throw new IllegalArgumentException("Each person can only be in a split once");
        }
        long n = memberIds.size();
        long base = amountCentavos / n;
        long leftover = amountCentavos % n;
        Map<Long, Long> shares = new LinkedHashMap<>();
        for (int i = 0; i < memberIds.size(); i++) {
            shares.put(memberIds.get(i), base + (i < leftover ? 1 : 0));
        }
        return shares;
    }

    /**
     * Split by shares (FR-08): someone with weight 2 pays twice as much as someone with weight 1.
     * Everyone gets their exact part rounded down; the leftover centavos go one each to the people
     * who lost the most to rounding, earlier members first on a tie. With equal weights this is
     * the same as {@link #splitEqually}.
     *
     * @param weights member id → weight, 1 to {@link #MAX_WEIGHT}, in a stable order
     * @return member id → share in centavos, in the same order
     */
    public static Map<Long, Long> splitByWeight(long amountCentavos, Map<Long, Long> weights) {
        checkAmount(amountCentavos);
        if (weights.isEmpty()) {
            throw new IllegalArgumentException("Choose at least one person to split with");
        }
        if (weights.values().stream().anyMatch(w -> w < 1 || w > MAX_WEIGHT)) {
            throw new IllegalArgumentException("Shares must be between 1 and " + MAX_WEIGHT);
        }
        long total = weights.values().stream().mapToLong(Long::longValue).sum();
        Map<Long, Long> shares = new LinkedHashMap<>();
        weights.forEach((id, weight) -> shares.put(id, amountCentavos * weight / total));

        long leftover = amountCentavos - shares.values().stream().mapToLong(Long::longValue).sum();
        // The sort is stable, so people who lost the same amount stay in the given order.
        weights.entrySet().stream()
                .sorted(Comparator.comparingLong(e -> -(amountCentavos * e.getValue() % total)))
                .limit(leftover)
                .forEach(e -> shares.merge(e.getKey(), 1L, Long::sum));
        return shares;
    }

    private static void checkAmount(long amountCentavos) {
        if (amountCentavos < 1 || amountCentavos > MAX_AMOUNT_CENTAVOS) {
            throw new IllegalArgumentException("Amount must be between ₱0.01 and ₱10,000,000.00");
        }
    }
}
