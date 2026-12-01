package dev.lncemnlo.ambag.money;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Splits an amount in centavos between members (FR-03). Pure logic, no database. */
public final class SplitCalculator {

    public static final long MAX_AMOUNT_CENTAVOS = 1_000_000_000L; // ₱10,000,000.00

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
        if (amountCentavos < 1 || amountCentavos > MAX_AMOUNT_CENTAVOS) {
            throw new IllegalArgumentException("Amount must be between ₱0.01 and ₱10,000,000.00");
        }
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
}
