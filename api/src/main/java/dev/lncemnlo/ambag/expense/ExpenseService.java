package dev.lncemnlo.ambag.expense;

import dev.lncemnlo.ambag.expense.ExpenseDtos.BalancesResponse;
import dev.lncemnlo.ambag.expense.ExpenseDtos.ExpenseRequest;
import dev.lncemnlo.ambag.expense.ExpenseDtos.ExpenseResponse;
import dev.lncemnlo.ambag.expense.ExpenseDtos.MemberBalance;
import dev.lncemnlo.ambag.expense.ExpenseDtos.Part;
import dev.lncemnlo.ambag.expense.ExpenseDtos.PaymentResponse;
import dev.lncemnlo.ambag.expense.ExpenseDtos.RecordPaymentRequest;
import dev.lncemnlo.ambag.expense.ExpenseDtos.ShareResponse;
import dev.lncemnlo.ambag.expense.ExpenseDtos.SplitType;
import dev.lncemnlo.ambag.expense.ExpenseDtos.SuggestedPayment;
import dev.lncemnlo.ambag.money.SettlementPlanner;
import dev.lncemnlo.ambag.money.SplitCalculator;
import dev.lncemnlo.ambag.web.ApiException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Records expenses and payments, and works out balances. Plain SQL: the money rules live in {@code money}. */
@Service
public class ExpenseService {

    private final JdbcTemplate jdbc;

    public ExpenseService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public ExpenseResponse add(long groupId, ExpenseRequest request) {
        Map<Long, String> members = membersOf(groupId);
        checkPayer(members, request);
        SplitType type = splitTypeOf(request);
        List<ShareResponse> shares = split(members, request);
        LocalDate spentOn = request.spentOn() != null ? request.spentOn() : LocalDate.now();
        String description = request.description().strip();

        Long id = jdbc.queryForObject(
                "INSERT INTO expenses (group_id, paid_by, description, amount_centavos, spent_on, split_type)"
                        + " VALUES (?, ?, ?, ?, ?, ?) RETURNING id",
                Long.class,
                groupId,
                request.paidBy(),
                description,
                request.amountCentavos(),
                spentOn,
                type.name());
        insertShares(id, shares);
        return new ExpenseResponse(id, description, request.amountCentavos(), request.paidBy(), spentOn, type, shares);
    }

    /** Replaces the whole expense, split included. Without a date, it keeps the one it has. */
    @Transactional
    public ExpenseResponse update(long groupId, long expenseId, ExpenseRequest request) {
        Map<Long, String> members = membersOf(groupId);
        checkPayer(members, request);
        SplitType type = splitTypeOf(request);
        List<ShareResponse> shares = split(members, request);
        String description = request.description().strip();

        // The update locks the row, so two edits at once can't mix their shares.
        LocalDate spentOn = jdbc
                .query(
                        "UPDATE expenses SET paid_by = ?, description = ?, amount_centavos = ?,"
                                + " spent_on = COALESCE(?::date, spent_on), split_type = ?"
                                + " WHERE id = ? AND group_id = ? RETURNING spent_on",
                        (rs, n) -> rs.getObject(1, LocalDate.class),
                        request.paidBy(),
                        description,
                        request.amountCentavos(),
                        request.spentOn(),
                        type.name(),
                        expenseId,
                        groupId)
                .stream()
                .findFirst()
                .orElseThrow(ExpenseService::expenseNotFound);
        jdbc.update("DELETE FROM expense_shares WHERE expense_id = ?", expenseId);
        insertShares(expenseId, shares);
        return new ExpenseResponse(
                expenseId, description, request.amountCentavos(), request.paidBy(), spentOn, type, shares);
    }

    @Transactional
    public void delete(long groupId, long expenseId) {
        if (jdbc.update("DELETE FROM expenses WHERE id = ? AND group_id = ?", expenseId, groupId) == 0) {
            throw expenseNotFound();
        }
    }

    private static ApiException expenseNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "Expense not found", "It may have been deleted already.");
    }

    private void insertShares(long expenseId, List<ShareResponse> shares) {
        shares.forEach(share -> jdbc.update(
                "INSERT INTO expense_shares (expense_id, member_id, share_centavos, weight) VALUES (?, ?, ?, ?)",
                expenseId,
                share.memberId(),
                share.shareCentavos(),
                share.weight()));
    }

    private static SplitType splitTypeOf(ExpenseRequest request) {
        return request.splitType() != null ? request.splitType() : SplitType.EQUAL;
    }

    private static void checkPayer(Map<Long, String> members, ExpenseRequest request) {
        if (!members.containsKey(request.paidBy())) {
            throw notInGroup("The person who paid isn't in this group.");
        }
    }

    /** What each person owes, sorted by member id so leftover centavos always go to the same people. */
    private static List<ShareResponse> split(Map<Long, String> members, ExpenseRequest request) {
        long amount = request.amountCentavos();
        if (splitTypeOf(request) == SplitType.EQUAL) {
            List<Long> ids = request.splitWith() != null ? request.splitWith() : List.of();
            checkPeople(members, ids);
            return toShares(SplitCalculator.splitEqually(amount, ids.stream().sorted().toList()), Map.of());
        }

        List<Part> parts = request.parts() != null ? request.parts() : List.of();
        checkPeople(members, parts.stream().map(Part::memberId).toList());
        Map<Long, Long> values = new TreeMap<>();
        parts.forEach(part -> values.put(part.memberId(), part.value()));

        if (request.splitType() == SplitType.SHARES) {
            if (values.values().stream().anyMatch(v -> v < 1 || v > SplitCalculator.MAX_WEIGHT)) {
                throw ApiException.onField("parts", "Use whole shares from 1 to 100.");
            }
            return toShares(SplitCalculator.splitByWeight(amount, values), values);
        }
        // Checked one by one before adding up, so the sum can't overflow.
        if (values.values().stream().anyMatch(v -> v < 1 || v > amount)) {
            throw ApiException.onField("parts", "Each amount has to be at least PHP 0.01 and no more than the total.");
        }
        long sum = values.values().stream().mapToLong(Long::longValue).sum();
        if (sum != amount) {
            throw ApiException.onField(
                    "parts", "The amounts add up to " + peso(sum) + ", but the expense is " + peso(amount) + ".");
        }
        return toShares(values, Map.of());
    }

    private static List<ShareResponse> toShares(Map<Long, Long> shares, Map<Long, Long> weights) {
        return shares.entrySet().stream()
                .map(e -> new ShareResponse(
                        e.getKey(),
                        e.getValue(),
                        weights.containsKey(e.getKey()) ? weights.get(e.getKey()).intValue() : null))
                .toList();
    }

    private static void checkPeople(Map<Long, String> members, List<Long> ids) {
        if (ids.isEmpty()) {
            throw ApiException.onField("splitWith", "Choose at least one person to split with.");
        }
        if (ids.stream().distinct().count() != ids.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Person listed twice", "Each person can only be in a split once.");
        }
        if (!members.keySet().containsAll(ids)) {
            throw notInGroup("Everyone in the split has to be in this group.");
        }
    }

    private static String peso(long centavos) {
        return String.format(Locale.ROOT, "PHP %,d.%02d", centavos / 100, centavos % 100);
    }

    /** Newest first (by date, then by when it was recorded). */
    @Transactional(readOnly = true)
    public List<ExpenseResponse> list(long groupId) {
        membersOf(groupId); // 404 for an unknown group
        Map<Long, List<ShareResponse>> sharesByExpense = new LinkedHashMap<>();
        jdbc.query(
                "SELECT s.expense_id, s.member_id, s.share_centavos, s.weight FROM expense_shares s"
                        + " JOIN expenses e ON e.id = s.expense_id WHERE e.group_id = ? ORDER BY s.member_id",
                rs -> {
                    sharesByExpense
                            .computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                            .add(new ShareResponse(rs.getLong(2), rs.getLong(3), rs.getObject(4, Integer.class)));
                },
                groupId);
        return jdbc.query(
                "SELECT id, description, amount_centavos, paid_by, spent_on, split_type FROM expenses"
                        + " WHERE group_id = ? ORDER BY spent_on DESC, id DESC",
                (rs, n) -> new ExpenseResponse(
                        rs.getLong("id"),
                        rs.getString("description"),
                        rs.getLong("amount_centavos"),
                        rs.getLong("paid_by"),
                        rs.getObject("spent_on", LocalDate.class),
                        SplitType.valueOf(rs.getString("split_type")),
                        sharesByExpense.getOrDefault(rs.getLong("id"), List.of())),
                groupId);
    }

    /** One member paid another back (F7). Part of what's owed is fine, and so is paying ahead. */
    @Transactional
    public PaymentResponse recordPayment(long groupId, RecordPaymentRequest request) {
        Map<Long, String> members = membersOf(groupId);
        if (!members.containsKey(request.fromMemberId()) || !members.containsKey(request.toMemberId())) {
            throw notInGroup("Both people have to be in this group.");
        }
        if (request.fromMemberId().equals(request.toMemberId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Same person", "Choose two different people.");
        }
        LocalDate paidOn = request.paidOn() != null ? request.paidOn() : LocalDate.now();
        Long id = jdbc.queryForObject(
                "INSERT INTO payments (group_id, from_member, to_member, amount_centavos, paid_on)"
                        + " VALUES (?, ?, ?, ?, ?) RETURNING id",
                Long.class,
                groupId,
                request.fromMemberId(),
                request.toMemberId(),
                request.amountCentavos(),
                paidOn);
        return new PaymentResponse(id, request.fromMemberId(), request.toMemberId(), request.amountCentavos(), paidOn);
    }

    /** Newest first (by date, then by when it was recorded). */
    @Transactional(readOnly = true)
    public List<PaymentResponse> listPayments(long groupId) {
        membersOf(groupId); // 404 for an unknown group
        return jdbc.query(
                "SELECT id, from_member, to_member, amount_centavos, paid_on FROM payments"
                        + " WHERE group_id = ? ORDER BY paid_on DESC, id DESC",
                (rs, n) -> new PaymentResponse(
                        rs.getLong("id"),
                        rs.getLong("from_member"),
                        rs.getLong("to_member"),
                        rs.getLong("amount_centavos"),
                        rs.getObject("paid_on", LocalDate.class)),
                groupId);
    }

    @Transactional
    public void deletePayment(long groupId, long paymentId) {
        int deleted = jdbc.update("DELETE FROM payments WHERE id = ? AND group_id = ?", paymentId, groupId);
        if (deleted == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Payment not found", "It may have been undone already.");
        }
    }

    /** FR-04 and FR-05: each member's net balance and suggested payments that settle everyone. */
    @Transactional(readOnly = true)
    public BalancesResponse balances(long groupId) {
        Map<Long, String> members = membersOf(groupId);
        Map<Long, Long> paid = sumBy(
                "SELECT paid_by, SUM(amount_centavos) FROM expenses WHERE group_id = ? GROUP BY paid_by", groupId);
        Map<Long, Long> owed = sumBy(
                "SELECT s.member_id, SUM(s.share_centavos) FROM expense_shares s"
                        + " JOIN expenses e ON e.id = s.expense_id WHERE e.group_id = ? GROUP BY s.member_id",
                groupId);
        Map<Long, Long> sent = sumBy(
                "SELECT from_member, SUM(amount_centavos) FROM payments WHERE group_id = ? GROUP BY from_member", groupId);
        Map<Long, Long> received = sumBy(
                "SELECT to_member, SUM(amount_centavos) FROM payments WHERE group_id = ? GROUP BY to_member", groupId);

        List<MemberBalance> rows = new ArrayList<>();
        Map<Long, Long> net = new LinkedHashMap<>();
        members.forEach((id, name) -> {
            long p = paid.getOrDefault(id, 0L);
            long s = owed.getOrDefault(id, 0L);
            long out = sent.getOrDefault(id, 0L);
            long in = received.getOrDefault(id, 0L);
            long balance = p - s + out - in;
            rows.add(new MemberBalance(id, name, p, s, out, in, balance));
            net.put(id, balance);
        });
        List<SuggestedPayment> payments = SettlementPlanner.plan(net).stream()
                .map(pay -> new SuggestedPayment(
                        pay.fromMemberId(),
                        members.get(pay.fromMemberId()),
                        pay.toMemberId(),
                        members.get(pay.toMemberId()),
                        pay.amountCentavos()))
                .toList();
        return new BalancesResponse(rows, payments);
    }

    /** Member id -> name, ordered by id; 404 when the group doesn't exist. */
    private Map<Long, String> membersOf(long groupId) {
        Integer groups = jdbc.queryForObject("SELECT count(*) FROM expense_groups WHERE id = ?", Integer.class, groupId);
        if (groups == null || groups == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Group not found", "It may have been removed.");
        }
        Map<Long, String> members = new LinkedHashMap<>();
        jdbc.query(
                "SELECT id, name FROM members WHERE group_id = ? ORDER BY id",
                rs -> {
                    members.put(rs.getLong("id"), rs.getString("name"));
                },
                groupId);
        return members;
    }

    private Map<Long, Long> sumBy(String sql, long groupId) {
        Map<Long, Long> out = new LinkedHashMap<>();
        jdbc.query(sql, rs -> {
            out.put(rs.getLong(1), rs.getLong(2));
        }, groupId);
        return out;
    }

    private static ApiException notInGroup(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, "Not in this group", detail);
    }
}
