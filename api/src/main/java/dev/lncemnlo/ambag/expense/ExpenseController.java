package dev.lncemnlo.ambag.expense;

import dev.lncemnlo.ambag.expense.ExpenseDtos.AddExpenseRequest;
import dev.lncemnlo.ambag.expense.ExpenseDtos.BalancesResponse;
import dev.lncemnlo.ambag.expense.ExpenseDtos.ExpenseResponse;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/groups/{groupId}")
public class ExpenseController {

    private final ExpenseService service;

    public ExpenseController(ExpenseService service) {
        this.service = service;
    }

    @PostMapping("/expenses")
    public ResponseEntity<ExpenseResponse> add(@PathVariable long groupId, @Valid @RequestBody AddExpenseRequest request) {
        ExpenseResponse expense = service.add(groupId, request);
        return ResponseEntity.created(URI.create("/api/groups/" + groupId + "/expenses")).body(expense);
    }

    @GetMapping("/expenses")
    public List<ExpenseResponse> list(@PathVariable long groupId) {
        return service.list(groupId);
    }

    @GetMapping("/balances")
    public BalancesResponse balances(@PathVariable long groupId) {
        return service.balances(groupId);
    }
}
