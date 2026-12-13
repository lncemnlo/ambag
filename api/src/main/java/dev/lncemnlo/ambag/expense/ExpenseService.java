package dev.lncemnlo.ambag.expense;

import dev.lncemnlo.ambag.expense.ExpenseDtos.AddExpenseRequest;
import dev.lncemnlo.ambag.expense.ExpenseDtos.BalancesResponse;
import dev.lncemnlo.ambag.expense.ExpenseDtos.ExpenseResponse;
import dev.lncemnlo.ambag.expense.ExpenseDtos.MemberBalance;
import dev.lncemnlo.ambag.expense.ExpenseDtos.PaymentResponse;
import dev.lncemnlo.ambag.expense.ExpenseDtos.RecordPaymentRequest;
import dev.lncemnlo.ambag.expense.ExpenseDtos.ShareResponse;
import dev.lncemnlo.ambag.expense.ExpenseDtos.SuggestedPayment;
import dev.lncemnlo.ambag.money.SettlementPlanner;
import dev.lncemnlo.ambag.money.SplitCalculator;
import dev.lncemnlo.ambag.web.ApiException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    public ExpenseResponse add(long groupId, AddExpenseRequest request) {
        Map<Long, String> members = membersOf(groupId);
        if (!members.containsKey(request.paidBy())) {
            throw notInGroup("The person who paid isn't in this group.");
        }
        List<Long> splitWith = request.splitWith().stream().distinct().sorted().toList();
        if (splitWith.size() != request.splitWith().size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Person listed twice", "Each person can only be in a split once.");
        }
        if (!members.keySet().containsAll(splitWith)) {
            throw notInGroup("Everyone in the split has to be in this group.");
        }

        // FR-03: sorted by member id, so the leftover centavos always go to the same people.
        Map<Long, Long> shares = SplitCalculator.splitEqually(request.amountCentavos(), splitWith);
        LocalDate spentOn = request.spentOn() != null ? request.spentOn() : LocalDate.now();
        String description = request.description().strip();

        Long id = jdbc.queryForObject(
                "INSERT INTO expenses (group_id, paid_by, description, amount_centavos, spent_on)"
                        + " VALUES (?, ?, ?, ?, ?) RETURNING id",
                Long.class,
                groupId,
                request.paidBy(),
                description,
                request.amountCentavos(),
                spentOn);
        shares.forEach((memberId, share) -> jdbc.update(
                "INSERT INTO expense_shares (expense_id, member_id, share_centavos) VALUES (?, ?, ?)",
                id,
                memberId,
                share));

        List<ShareResponse> shareList = shares.entrySet().stream()
                .map(e -> new ShareResponse(e.getKey(), e.getValue()))
                .toList();
        return new ExpenseResponse(id, description, request.amountCentavos(), request.paidBy(), spentOn, shareList);
    }

    /** Newest first (by date, then by when it was recorded). */
    @Transactional(readOnly = true)
    public List<ExpenseResponse> list(long groupId) {
        membersOf(groupId); // 404 for an unknown group
        Map<Long, List<ShareResponse>> sharesByExpense = new LinkedHashMap<>();
        jdbc.query(
                "SELECT s.expense_id, s.member_id, s.share_centavos FROM expense_shares s"
                        + " JOIN expenses e ON e.id = s.expense_id WHERE e.group_id = ? ORDER BY s.member_id",
                rs -> {
                    sharesByExpense
                            .computeIfAbsent(rs.getLong(1), k -> new ArrayList<>())
                            .add(new ShareResponse(rs.getLong(2), rs.getLong(3)));
                },
                groupId);
        return jdbc.query(
                "SELECT id, description, amount_centavos, paid_by, spent_on FROM expenses"
                        + " WHERE group_id = ? ORDER BY spent_on DESC, id DESC",
                (rs, n) -> new ExpenseResponse(
                        rs.getLong("id"),
                        rs.getString("description"),
                        rs.getLong("amount_centavos"),
                        rs.getLong("paid_by"),
                        rs.getObject("spent_on", LocalDate.class),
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

    /** FR-04 and FR-05: each member's net balance and the fewest payments that settle everyone. */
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
