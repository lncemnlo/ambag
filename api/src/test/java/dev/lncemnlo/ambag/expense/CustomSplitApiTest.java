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

/** Exact amounts and shares (F8) through the real API and a real PostgreSQL database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomSplitApiTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    /** Group 1 has Ana (1), Ben (2) and Carl (3); group 2 has Dina (4). */
    @BeforeEach
    void twoGroups() {
        jdbc.execute("TRUNCATE members, expense_groups RESTART IDENTITY CASCADE");
        jdbc.update("INSERT INTO expense_groups (name) VALUES ('Unit 4B'), ('Siargao 2026')");
        jdbc.update("INSERT INTO members (group_id, name) VALUES (1, 'Ana'), (1, 'Ben'), (1, 'Carl'), (2, 'Dina')");
    }

    private MvcTestResult add(long amount, String split) {
        return mvc.post()
                .uri("/api/groups/1/expenses")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"description\": \"Rent\", \"amountCentavos\": " + amount + ", \"paidBy\": 1, " + split + "}")
                .exchange();
    }

    private static String parts(String type, long... memberThenValue) {
        StringBuilder parts = new StringBuilder();
        for (int i = 0; i < memberThenValue.length; i += 2) {
            parts.append(i == 0 ? "" : ",")
                    .append("{\"memberId\": ").append(memberThenValue[i])
                    .append(", \"value\": ").append(memberThenValue[i + 1]).append("}");
        }
        return "\"splitType\": \"" + type + "\", \"parts\": [" + parts + "]";
    }

    @Test
    void exactAmountsAreKeptAndCountInTheBalances() {
        MvcTestResult result = add(1000_00, parts("EXACT", 3, 250_00, 1, 750_00));
        assertThat(result).hasStatus(HttpStatus.CREATED);
        assertThat(result).bodyJson().extractingPath("$.splitType").isEqualTo("EXACT");

        var balances = assertThat(mvc.get().uri("/api/groups/1/balances")).hasStatusOk().bodyJson();
        balances.extractingPath("$.members[*].balanceCentavos").asArray().containsExactly(25000, 0, -25000);
    }

    @Test
    void sharesSplitByWeightAndTheListRemembersTheWeights() {
        assertThat(add(10_000_00, parts("SHARES", 1, 2, 2, 1, 3, 1))).hasStatus(HttpStatus.CREATED);

        var list = assertThat(mvc.get().uri("/api/groups/1/expenses")).hasStatusOk().bodyJson();
        list.extractingPath("$[0].splitType").isEqualTo("SHARES");
        list.extractingPath("$[0].shares[*].shareCentavos").asArray().containsExactly(500000, 250000, 250000);
        list.extractingPath("$[0].shares[*].weight").asArray().containsExactly(2, 1, 1);
    }

    @Test
    void anEqualSplitIsTheDefaultAndHasNoWeights() {
        MvcTestResult result = add(100, "\"splitWith\": [1, 2]");
        assertThat(result).bodyJson().extractingPath("$.splitType").isEqualTo("EQUAL");
        assertThat(result).bodyJson().doesNotHavePath("$.shares[0].weight");
    }

    @Test
    void exactAmountsHaveToAddUp() {
        MvcTestResult result = add(1000_00, parts("EXACT", 1, 750_00, 2, 200_00));
        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors.parts")
                .isEqualTo("The amounts add up to PHP 950.00, but the expense is PHP 1,000.00.");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM expenses", Integer.class)).isZero();
    }

    @Test
    void refusesValuesOutOfRange() {
        // -100 + 200 adds up to 100, but nobody can owe a negative amount.
        assertThat(add(100, parts("EXACT", 1, -100, 2, 200))).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(add(100, parts("EXACT", 1, Long.MAX_VALUE, 2, Long.MAX_VALUE))).hasStatus(HttpStatus.BAD_REQUEST);
        for (long weight : new long[] {0, 101}) {
            assertThat(add(100, parts("SHARES", 1, weight, 2, 1))).bodyJson().extractingPath("$.errors.parts")
                    .isEqualTo("Use whole shares from 1 to 100.");
        }
    }

    @Test
    void refusesMissingRepeatedOrOutsidePeople() {
        assertThat(add(100, parts("SHARES"))).bodyJson().extractingPath("$.errors.splitWith")
                .isEqualTo("Choose at least one person to split with.");
        assertThat(add(100, parts("SHARES", 1, 1, 1, 1))).bodyJson().extractingPath("$.title")
                .isEqualTo("Person listed twice");
        assertThat(add(100, parts("EXACT", 1, 50, 4, 50))).bodyJson().extractingPath("$.title")
                .isEqualTo("Not in this group");
        assertThat(add(100, "\"splitType\": \"EXACT\", \"parts\": [null]")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(add(100, "\"splitType\": \"EXACT\", \"parts\": [{\"memberId\": 1}]")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(add(100, "\"splitWith\": [null]")).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(add(100, "\"splitType\": \"HALF\", \"splitWith\": [1]")).hasStatus(HttpStatus.BAD_REQUEST);
    }
}
