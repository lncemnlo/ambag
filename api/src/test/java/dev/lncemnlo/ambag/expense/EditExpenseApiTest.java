package dev.lncemnlo.ambag.expense;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Fixing mistakes in an expense, through the real API and a real PostgreSQL database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class EditExpenseApiTest {

    static final String RENT = "/api/groups/1/expenses/1";
    static final String RENT_FROM_THE_OTHER_GROUP = "/api/groups/2/expenses/1";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    /** Ana (1) paid PHP 900.00 for herself, Ben (2) and Carl (3). Dina (4) is in another group. */
    @BeforeEach
    void anaPaidRent() {
        jdbc.execute("TRUNCATE members, expense_groups RESTART IDENTITY CASCADE");
        jdbc.update("INSERT INTO expense_groups (name) VALUES ('Unit 4B'), ('Siargao 2026')");
        jdbc.update("INSERT INTO members (group_id, name) VALUES (1, 'Ana'), (1, 'Ben'), (1, 'Carl'), (2, 'Dina')");
        assertThat(mvc.post()
                        .uri("/api/groups/1/expenses")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\": \"Rent\", \"amountCentavos\": 90000, \"paidBy\": 1,"
                                + " \"splitWith\": [1, 2, 3], \"spentOn\": \"2026-12-01\"}"))
                .hasStatus(HttpStatus.CREATED);
    }

    private MvcTestResult put(String uri, String json) {
        return mvc.put().uri(uri).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private void assertBalances(Integer... balances) {
        assertThat(mvc.get().uri("/api/groups/1/balances")).hasStatusOk().bodyJson()
                .extractingPath("$.members[*].balanceCentavos").asArray().containsExactly((Object[]) balances);
    }

    @Test
    void editingReplacesTheSplitAndTheBalances() {
        MvcTestResult result = put(RENT, "{\"description\": \" Rent, December \", \"amountCentavos\": 80000, \"paidBy\": 2,"
                + " \"splitType\": \"SHARES\", \"parts\": [{\"memberId\": 1, \"value\": 3}, {\"memberId\": 2, \"value\": 1}]}");
        assertThat(result).hasStatusOk();
        assertThat(result).bodyJson().extractingPath("$.description").isEqualTo("Rent, December");
        assertThat(result).bodyJson().extractingPath("$.spentOn").isEqualTo("2026-12-01"); // kept

        assertBalances(-60000, 60000, 0); // Carl is out of it
        var list = assertThat(mvc.get().uri("/api/groups/1/expenses")).bodyJson();
        list.extractingPath("$[*].id").asArray().containsExactly(1);
        list.extractingPath("$[0].shares[*].memberId").asArray().containsExactly(1, 2);
    }

    @Test
    void aRefusedEditChangesNothing() {
        assertThat(put(RENT, "{\"description\": \"Rent\", \"amountCentavos\": 500, \"paidBy\": 1, \"splitWith\": [1, 4]}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(put(RENT, "{\"description\": \"\", \"amountCentavos\": 500, \"paidBy\": 1, \"splitWith\": [1]}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
        assertBalances(60000, -30000, -30000);
    }

    @Test
    void deletingRemovesItFromTheBalances() {
        assertThat(mvc.delete().uri(RENT)).hasStatus(HttpStatus.NO_CONTENT);
        assertBalances(0, 0, 0);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM expense_shares", Integer.class)).isZero();

        MvcTestResult again = mvc.delete().uri(RENT).exchange();
        assertThat(again).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(again).bodyJson().extractingPath("$.detail").isEqualTo("It may have been deleted already.");
    }

    @Test
    void anotherGroupCannotEditOrDeleteIt() {
        assertThat(put(RENT_FROM_THE_OTHER_GROUP,
                        "{\"description\": \"Mine\", \"amountCentavos\": 500, \"paidBy\": 4, \"splitWith\": [4]}"))
                .hasStatus(HttpStatus.NOT_FOUND);
        assertThat(mvc.delete().uri(RENT_FROM_THE_OTHER_GROUP)).hasStatus(HttpStatus.NOT_FOUND);
        assertBalances(60000, -30000, -30000);
    }
}
