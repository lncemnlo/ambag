package dev.lncemnlo.ambag.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

/** Settling up through the real API and a real PostgreSQL database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentApiTest {

    // RESTART IDENTITY makes the ids predictable: one house with Ana, Ben and Carl, one trip with Dina.
    static final long HOUSE = 1;
    static final long TRIP = 2;
    static final long ANA = 1;
    static final long BEN = 2;
    static final long CARL = 3;
    static final long DINA = 4;

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    /** Ana paid PHP 900.00 for all three, so Ben and Carl each owe her 300.00. */
    @BeforeEach
    void anaPaidForEveryone() {
        jdbc.execute("TRUNCATE members, expense_groups RESTART IDENTITY CASCADE");
        jdbc.update("INSERT INTO expense_groups (name) VALUES ('Unit 4B'), ('Siargao 2026')");
        jdbc.update("INSERT INTO members (group_id, name) VALUES (1, 'Ana'), (1, 'Ben'), (1, 'Carl'), (2, 'Dina')");
        assertThat(post("/expenses", "{\"description\": \"Rent\", \"amountCentavos\": 90000, \"paidBy\": 1, \"splitWith\": [1, 2, 3]}"))
                .hasStatus(HttpStatus.CREATED);
    }

    private MvcTestResult post(String path, String json) {
        return mvc.post()
                .uri("/api/groups/" + HOUSE + path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    private MvcTestResult pay(long from, long to, long amount) {
        return post("/payments", "{\"fromMemberId\": " + from + ", \"toMemberId\": " + to + ", \"amountCentavos\": " + amount
                + ", \"paidOn\": \"2026-12-13\"}");
    }

    private void assertBalances(Integer... balances) {
        var json = assertThat(mvc.get().uri("/api/groups/" + HOUSE + "/balances")).hasStatusOk().bodyJson();
        json.extractingPath("$.members[*].balanceCentavos").asArray().containsExactly((Object[]) balances);
    }

    @Test
    void payingBackSettlesThatPerson() {
        MvcTestResult result = pay(BEN, ANA, 30000);
        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.paidOn").isEqualTo("2026-12-13");

        assertBalances(30000, 0, -30000);
        var json = assertThat(mvc.get().uri("/api/groups/" + HOUSE + "/balances")).bodyJson();
        json.extractingPath("$.members[*].sentCentavos").asArray().containsExactly(0, 30000, 0);
        json.extractingPath("$.members[*].receivedCentavos").asArray().containsExactly(30000, 0, 0);
        json.extractingPath("$.payments[*].fromName").asArray().containsExactly("Carl");
    }

    @Test
    void payingPartLeavesTheRestAndPayingTooMuchIsOwedBack() {
        pay(BEN, ANA, 10000);
        pay(CARL, ANA, 35000);
        assertBalances(15000, -20000, 5000);
    }

    @Test
    void undoingAPaymentBringsTheDebtBack() {
        pay(BEN, ANA, 30000);
        assertThat(mvc.delete().uri("/api/groups/" + HOUSE + "/payments/1")).hasStatus(HttpStatus.NO_CONTENT);
        assertBalances(60000, -30000, -30000);

        MvcTestResult again = mvc.delete().uri("/api/groups/" + HOUSE + "/payments/1").exchange();
        assertThat(again).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(again).bodyJson().extractingPath("$.detail").isEqualTo("It may have been undone already.");
    }

    @Test
    void anotherGroupCannotUndoThePayment() {
        pay(BEN, ANA, 30000);
        assertThat(mvc.delete().uri("/api/groups/" + TRIP + "/payments/1")).hasStatus(HttpStatus.NOT_FOUND);
        assertBalances(30000, 0, -30000);
    }

    @Test
    void listsPaymentsNewestFirst() {
        post("/payments", "{\"fromMemberId\": 2, \"toMemberId\": 1, \"amountCentavos\": 100, \"paidOn\": \"2026-12-14\"}");
        pay(CARL, ANA, 200);
        pay(CARL, ANA, 300);
        var json = assertThat(mvc.get().uri("/api/groups/" + HOUSE + "/payments")).hasStatusOk().bodyJson();
        json.extractingPath("$[*].amountCentavos").asArray().containsExactly(100, 300, 200);
        json.extractingPath("$[0].fromMemberId").isEqualTo((int) BEN);
        assertThat(mvc.get().uri("/api/groups/" + TRIP + "/payments")).bodyJson().isEqualTo("[]");
    }

    @Test
    void refusesPeopleOutsideTheGroupAndPayingYourself() {
        MvcTestResult outsider = pay(DINA, ANA, 100);
        assertThat(outsider).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(outsider).bodyJson().extractingPath("$.detail").isEqualTo("Both people have to be in this group.");

        MvcTestResult self = pay(ANA, ANA, 100);
        assertThat(self).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(self).bodyJson().extractingPath("$.detail").isEqualTo("Choose two different people.");
        assertBalances(60000, -30000, -30000);
    }

    @Test
    void validatesTheAmountAndPeople() {
        assertThat(pay(BEN, ANA, 0)).bodyJson().extractingPath("$.errors.amountCentavos")
                .isEqualTo("Enter an amount of at least PHP 0.01.");
        assertThat(pay(BEN, ANA, 1_000_000_001L)).hasStatus(HttpStatus.BAD_REQUEST);
        var empty = assertThat(post("/payments", "{}")).hasStatus(HttpStatus.BAD_REQUEST).bodyJson();
        empty.extractingPath("$.errors.fromMemberId").isEqualTo("Choose who paid.");
        empty.extractingPath("$.errors.toMemberId").isEqualTo("Choose who was paid.");
    }

    @Test
    void unknownGroupIsNotFound() {
        assertThat(mvc.get().uri("/api/groups/999/payments")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void theDatabaseItselfRefusesPayingYourself() {
        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO payments (group_id, from_member, to_member, amount_centavos) VALUES (1, 1, 1, 100)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
