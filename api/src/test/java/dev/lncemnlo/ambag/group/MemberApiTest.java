package dev.lncemnlo.ambag.group;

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

/** Renaming and removing people, through the real API and a real PostgreSQL database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MemberApiTest {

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

    private MvcTestResult rename(long group, long member, String name) {
        return mvc.put()
                .uri("/api/groups/" + group + "/members/" + member)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\": \"" + name + "\"}")
                .exchange();
    }

    private MvcTestResult remove(long group, long member) {
        return mvc.delete().uri("/api/groups/" + group + "/members/" + member).exchange();
    }

    private void assertPeople(Object... names) {
        assertThat(mvc.get().uri("/api/groups/1")).hasStatusOk().bodyJson()
                .extractingPath("$.members[*].name").asArray().containsExactly(names);
    }

    @Test
    void renamesAPersonEvenJustTheCapitals() {
        assertThat(rename(1, 2, "  Benjie ")).hasStatusOk().bodyJson().extractingPath("$.name").isEqualTo("Benjie");
        assertThat(rename(1, 1, "ANA")).hasStatusOk();
        assertPeople("ANA", "Benjie", "Carl");
    }

    @Test
    void refusesANameSomeoneElseHasOrABlankOne() {
        MvcTestResult taken = rename(1, 2, "ana");
        assertThat(taken).hasStatus(HttpStatus.CONFLICT);
        assertThat(taken).bodyJson().extractingPath("$.title").isEqualTo("Name already in this group");
        assertThat(rename(1, 2, " ")).hasStatus(HttpStatus.BAD_REQUEST);
        assertPeople("Ana", "Ben", "Carl");
    }

    @Test
    void removesSomeoneWithNoExpensesOrPayments() {
        assertThat(remove(1, 2)).hasStatus(HttpStatus.NO_CONTENT);
        assertPeople("Ana", "Carl");
        assertThat(remove(1, 2)).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void keepsAnyoneWhoPaidSharesOrSettledUp() {
        // Ana paid for something only Ben used; Carl sent Ben a payment.
        jdbc.update("INSERT INTO expenses (group_id, paid_by, description, amount_centavos) VALUES (1, 1, 'Load', 100)");
        jdbc.update("INSERT INTO expense_shares (expense_id, member_id, share_centavos) VALUES (1, 2, 100)");
        jdbc.update("INSERT INTO payments (group_id, from_member, to_member, amount_centavos) VALUES (1, 3, 2, 50)");

        for (long person : new long[] {1, 2, 3}) {
            assertThat(remove(1, person)).hasStatus(HttpStatus.CONFLICT);
        }
        assertThat(remove(1, 1)).bodyJson().extractingPath("$.detail")
                .isEqualTo("Ana is in this group's expenses or payments. Change or delete those first.");
        assertPeople("Ana", "Ben", "Carl");
    }

    @Test
    void onlyThroughTheirOwnGroup() {
        assertThat(rename(1, 4, "Dinah")).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(remove(1, 4)).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(jdbc.queryForObject("SELECT name FROM members WHERE id = 4", String.class)).isEqualTo("Dina");
    }
}
