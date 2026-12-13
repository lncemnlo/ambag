package dev.lncemnlo.ambag.expense;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public final class ExpenseDtos {

    private ExpenseDtos() {}

    public record AddExpenseRequest(
            @NotBlank(message = "Say what it was for, like Groceries or Meralco bill.")
                    @Size(max = 80, message = "Keep the description to 80 characters.")
                    String description,
            @NotNull(message = "Enter the amount.")
                    @Min(value = 1, message = "Enter an amount of at least PHP 0.01.")
                    @Max(value = 1_000_000_000L, message = "The amount can't be more than PHP 10,000,000.00.")
                    Long amountCentavos,
            @NotNull(message = "Choose who paid.") Long paidBy,
            @NotEmpty(message = "Choose at least one person to split with.") List<Long> splitWith,
            LocalDate spentOn) {}

    public record ShareResponse(long memberId, long shareCentavos) {}

    public record ExpenseResponse(
            long id,
            String description,
            long amountCentavos,
            long paidBy,
            LocalDate spentOn,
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
