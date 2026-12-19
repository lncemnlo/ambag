package dev.lncemnlo.ambag.expense;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public final class ExpenseDtos {

    private ExpenseDtos() {}

    public enum SplitType {
        EQUAL,
        /** Each part's value is what that person owes, in centavos. */
        EXACT,
        /** Each part's value is a weight: 2 pays twice as much as 1. */
        SHARES
    }

    /** One person in a custom split. */
    public record Part(
            @NotNull(message = "Choose a person.") Long memberId,
            @NotNull(message = "Enter a value for each person.") Long value) {}

    /** An equal split lists people in {@code splitWith}; the other types use {@code parts}. */
    public record ExpenseRequest(
            @NotBlank(message = "Say what it was for, like Groceries or Meralco bill.")
                    @Size(max = 80, message = "Keep the description to 80 characters.")
                    String description,
            @NotNull(message = "Enter the amount.")
                    @Min(value = 1, message = "Enter an amount of at least PHP 0.01.")
                    @Max(value = 1_000_000_000L, message = "The amount can't be more than PHP 10,000,000.00.")
                    Long amountCentavos,
            @NotNull(message = "Choose who paid.") Long paidBy,
            SplitType splitType,
            List<Long> splitWith,
            @Valid List<@NotNull(message = "Choose a person.") Part> parts,
            LocalDate spentOn) {}

    /** {@code weight} is only there when the expense is split by shares. */
    public record ShareResponse(
            long memberId, long shareCentavos, @JsonInclude(JsonInclude.Include.NON_NULL) Integer weight) {}

    public record ExpenseResponse(
            long id,
            String description,
            long amountCentavos,
            long paidBy,
            LocalDate spentOn,
            SplitType splitType,
            List<ShareResponse> shares) {}

    public record RecordPaymentRequest(
            @NotNull(message = "Choose who paid.") Long fromMemberId,
            @NotNull(message = "Choose who was paid.") Long toMemberId,
            @NotNull(message = "Enter the amount.")
                    @Min(value = 1, message = "Enter an amount of at least PHP 0.01.")
                    @Max(value = 1_000_000_000L, message = "The amount can't be more than PHP 10,000,000.00.")
                    Long amountCentavos,
            LocalDate paidOn) {}

    public record PaymentResponse(long id, long fromMemberId, long toMemberId, long amountCentavos, LocalDate paidOn) {}

    /**
     * FR-04: balance = paid - shares + payments sent - payments received. Positive means the group
     * owes this person.
     */
    public record MemberBalance(
            long memberId,
            String name,
            long paidCentavos,
            long shareCentavos,
            long sentCentavos,
            long receivedCentavos,
            long balanceCentavos) {}

    public record SuggestedPayment(long fromMemberId, String fromName, long toMemberId, String toName, long amountCentavos) {}

    public record BalancesResponse(List<MemberBalance> members, List<SuggestedPayment> payments) {}
}
