package dev.lncemnlo.ambag.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Expenses and balances through the real API and a real PostgreSQL database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ExpenseApiTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    long group;
    long ana;
    long ben;
    long carl;

    @BeforeEach
    void groupOfThree() {
        jdbc.execute("TRUNCATE members, expense_groups RESTART IDENTITY CASCADE");
        group = idFrom(post("/api/groups", "{\"name\": \"Unit 4B\"}"), "$.id");
        ana = idFrom(post("/api/groups/" + group + "/members", "{\"name\": \"Ana\"}"), "$.id");
        ben = idFrom(post("/api/groups/" + group + "/members", "{\"name\": \"Ben\"}"), "$.id");
        carl = idFrom(post("/api/groups/" + group + "/members", "{\"name\": \"Carl\"}"), "$.id");
    }

    private MvcTestResult post(String path, String json) {
        return mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private long idFrom(MvcTestResult result, String path) {
        assertThat(result).hasStatus(HttpStatus.CREATED);
        try {
            return ((Number) JsonPath.read(result.getResponse().getContentAsString(), path)).longValue();
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private MvcTestResult addExpense(String description, long amount, long paidBy, long... splitWith) {
        StringBuilder ids = new StringBuilder();
        for (long id : splitWith) {
            ids.append(ids.isEmpty() ? "" : ",").append(id);
        }
        return post(
                "/api/groups/" + group + "/expenses",
                "{\"description\": \"" + description + "\", \"amountCentavos\": " + amount + ", \"paidBy\": " + paidBy
                        + ", \"splitWith\": [" + ids + "], \"spentOn\": \"2026-12-05\"}");
    }

    @Test
    void recordsAnExpenseSplitEquallyWithLeftoverCentavosToTheFirstPeople() {
        MvcTestResult result = addExpense("  Groceries  ", 100_00 + 1, ana, carl, ana, ben); // PHP 100.01

        assertThat(result).hasStatus(HttpStatus.CREATED);
        var json = assertThat(result).bodyJson();
        json.extractingPath("$.description").isEqualTo("Groceries");
        json.extractingPath("$.spentOn").isEqualTo("2026-12-05");
        // 10,001 / 3 = 3,333 rem 2. Sorted by member id, Ana and Ben get the 2 extra centavos.
        json.extractingPath("$.shares[*].memberId").asArray().containsExactly((int) ana, (int) ben, (int) carl);
        json.extractingPath("$.shares[*].shareCentavos").asArray().containsExactly(3334, 3334, 3333);
    }

    @Test
    void balancesAndSuggestedPaymentsSettleEveryone() {
        addExpense("Rent", 9000_00, ana, ana, ben, carl); // each owes 3,000
        addExpense("Meralco", 3000_00, ben, ana, ben, carl); // each owes 1,000

        var json = assertThat(mvc.get().uri("/api/groups/" + group + "/balances")).hasStatusOk().bodyJson();
        json.extractingPath("$.members[*].name").asArray().containsExactly("Ana", "Ben", "Carl");
        json.extractingPath("$.members[*].paidCentavos").asArray().containsExactly(900000, 300000, 0);
        json.extractingPath("$.members[*].shareCentavos").asArray().containsExactly(400000, 400000, 400000);
        json.extractingPath("$.members[*].balanceCentavos").asArray().containsExactly(500000, -100000, -400000);
        // Carl pays Ana 4,000 and Ben pays Ana 1,000: two payments for three people.
        json.extractingPath("$.payments[*].fromName").asArray().containsExactly("Carl", "Ben");
        json.extractingPath("$.payments[*].toName").asArray().containsExactly("Ana", "Ana");
        json.extractingPath("$.payments[*].amountCentavos").asArray().containsExactly(400000, 100000);
    }

    @Test
    void aGroupWithNoExpensesIsSettled() {
        var json = assertThat(mvc.get().uri("/api/groups/" + group + "/balances")).hasStatusOk().bodyJson();
        json.extractingPath("$.members[*].balanceCentavos").asArray().containsExactly(0, 0, 0);
        json.extractingPath("$.payments").asArray().isEmpty();
    }

    @Test
    void listsExpensesNewestFirstWithTheirShares() {
        post("/api/groups/" + group + "/expenses",
                "{\"description\": \"Older\", \"amountCentavos\": 200, \"paidBy\": " + ana + ", \"splitWith\": [" + ana + ","
                        + ben + "], \"spentOn\": \"2026-12-01\"}");
        addExpense("Newer", 300, ben, ben, carl);

        var json = assertThat(mvc.get().uri("/api/groups/" + group + "/expenses")).hasStatusOk().bodyJson();
        json.extractingPath("$[*].description").asArray().containsExactly("Newer", "Older");
        json.extractingPath("$[1].shares[*].shareCentavos").asArray().containsExactly(100, 100);
    }

    @Test
    void refusesPeopleFromAnotherGroup() {
        long trip = idFrom(post("/api/groups", "{\"name\": \"Siargao 2026\"}"), "$.id");
        long dina = idFrom(post("/api/groups/" + trip + "/members", "{\"name\": \"Dina\"}"), "$.id");

        MvcTestResult wrongPayer = addExpense("Lunch", 500, dina, ana, ben);
        assertThat(wrongPayer).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(wrongPayer).bodyJson().extractingPath("$.detail").isEqualTo("The person who paid isn't in this group.");

        MvcTestResult wrongSplit = addExpense("Lunch", 500, ana, ana, dina);
        assertThat(wrongSplit).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(wrongSplit).bodyJson().extractingPath("$.detail").isEqualTo("Everyone in the split has to be in this group.");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM expenses", Integer.class)).isZero();
    }

    @Test
    void validatesTheRequestWithFieldMessages() {
        MvcTestResult blank = addExpense(" ", 500, ana, ana);
        assertThat(blank).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(blank).bodyJson().extractingPath("$.errors.description")
                .isEqualTo("Say what it was for, like Groceries or Meralco bill.");

        assertThat(addExpense("Lunch", 0, ana, ana)).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(addExpense("Lunch", 1_000_000_001L, ana, ana)).hasStatus(HttpStatus.BAD_REQUEST);

        MvcTestResult nobody = addExpense("Lunch", 500, ana);
        assertThat(nobody).bodyJson().extractingPath("$.errors.splitWith").isEqualTo("Choose at least one person to split with.");

        MvcTestResult twice = addExpense("Lunch", 500, ana, ben, ben);
        assertThat(twice).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(twice).bodyJson().extractingPath("$.title").isEqualTo("Person listed twice");
    }

    @Test
    void unknownGroupIsNotFound() {
        assertThat(mvc.get().uri("/api/groups/999/balances")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.get().uri("/api/groups/999/expenses")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(post("/api/groups/999/expenses",
                        "{\"description\": \"x\", \"amountCentavos\": 1, \"paidBy\": 1, \"splitWith\": [1]}"))
                .hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void theDatabaseItselfRefusesOutOfRangeAmounts() {
        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO expenses (group_id, paid_by, description, amount_centavos) VALUES (?, ?, 'x', 0)",
                        group,
                        ana))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
