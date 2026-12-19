package dev.lncemnlo.ambag.expense;

import dev.lncemnlo.ambag.expense.ExpenseDtos.BalancesResponse;
import dev.lncemnlo.ambag.expense.ExpenseDtos.ExpenseRequest;
import dev.lncemnlo.ambag.expense.ExpenseDtos.ExpenseResponse;
import dev.lncemnlo.ambag.expense.ExpenseDtos.PaymentResponse;
import dev.lncemnlo.ambag.expense.ExpenseDtos.RecordPaymentRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/groups/{groupId}")
public class ExpenseController {

    private final ExpenseService service;

    public ExpenseController(ExpenseService service) {
        this.service = service;
    }

    @PostMapping("/expenses")
    public ResponseEntity<ExpenseResponse> add(@PathVariable long groupId, @Valid @RequestBody ExpenseRequest request) {
        ExpenseResponse expense = service.add(groupId, request);
        return ResponseEntity.created(URI.create("/api/groups/" + groupId + "/expenses")).body(expense);
    }

    @GetMapping("/expenses")
    public List<ExpenseResponse> list(@PathVariable long groupId) {
        return service.list(groupId);
    }

    @PutMapping("/expenses/{expenseId}")
    public ExpenseResponse update(
            @PathVariable long groupId, @PathVariable long expenseId, @Valid @RequestBody ExpenseRequest request) {
        return service.update(groupId, expenseId, request);
    }

    @DeleteMapping("/expenses/{expenseId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long groupId, @PathVariable long expenseId) {
        service.delete(groupId, expenseId);
    }

    @PostMapping("/payments")
    public ResponseEntity<PaymentResponse> pay(@PathVariable long groupId, @Valid @RequestBody RecordPaymentRequest request) {
        PaymentResponse payment = service.recordPayment(groupId, request);
        return ResponseEntity.created(URI.create("/api/groups/" + groupId + "/payments")).body(payment);
    }

    @GetMapping("/payments")
    public List<PaymentResponse> payments(@PathVariable long groupId) {
        return service.listPayments(groupId);
    }

    /** Undo a payment recorded by mistake. */
    @DeleteMapping("/payments/{paymentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void undoPayment(@PathVariable long groupId, @PathVariable long paymentId) {
        service.deletePayment(groupId, paymentId);
    }

    @GetMapping("/balances")
    public BalancesResponse balances(@PathVariable long groupId) {
        return service.balances(groupId);
    }
}
