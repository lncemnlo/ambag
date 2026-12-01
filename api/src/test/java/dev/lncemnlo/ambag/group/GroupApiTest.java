package dev.lncemnlo.ambag.group;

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

/** Runs the real API against a real PostgreSQL database built by the Flyway migrations. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GroupApiTest {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void emptyTables() {
        jdbc.execute("TRUNCATE members, expense_groups RESTART IDENTITY CASCADE");
    }

    private MvcTestResult post(String path, String json) {
        return mvc.post().uri(path).contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    private long createGroup(String name) {
        MvcTestResult result = post("/api/groups", "{\"name\": \"" + name + "\"}");
        assertThat(result).hasStatus(HttpStatus.CREATED);
        String location = result.getResponse().getHeader("Location");
        return Long.parseLong(location.substring(location.lastIndexOf('/') + 1));
    }

    @Test
    void createsAGroupAndReadsItBack() {
        MvcTestResult created = post("/api/groups", "{\"name\": \"  Unit 4B  \"}");

        assertThat(created).hasStatus(HttpStatus.CREATED).hasHeader("Location", "/api/groups/1");
        assertThat(created).bodyJson().extractingPath("$.name").isEqualTo("Unit 4B");
        assertThat(created).bodyJson().extractingPath("$.members").asArray().isEmpty();

        assertThat(mvc.get().uri("/api/groups/1")).hasStatusOk().bodyJson().extractingPath("$.name").isEqualTo("Unit 4B");
    }

    @Test
    void listsGroupsNewestFirstWithTheirMembers() {
        long house = createGroup("Unit 4B");
        long trip = createGroup("Siargao 2026");
        post("/api/groups/" + house + "/members", "{\"name\": \"Ana\"}");
        post("/api/groups/" + house + "/members", "{\"name\": \"Ben\"}");

        var list = assertThat(mvc.get().uri("/api/groups")).hasStatusOk().bodyJson();
        list.extractingPath("$[*].id").asArray().containsExactly((int) trip, (int) house);
        list.extractingPath("$[1].members[*].name").asArray().containsExactly("Ana", "Ben");
    }

    @Test
    void rejectsABlankGroupNameWithAFieldMessage() {
        MvcTestResult result = post("/api/groups", "{\"name\": \"   \"}");

        assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
        assertThat(result).bodyJson().extractingPath("$.errors.name").isEqualTo("Enter a group name, like Unit 4B or Siargao 2026.");
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Enter a group name, like Unit 4B or Siargao 2026.");
    }

    @Test
    void rejectsNamesThatAreTooLong() {
        assertThat(post("/api/groups", "{\"name\": \"" + "x".repeat(61) + "\"}")).hasStatus(HttpStatus.BAD_REQUEST);
        long group = createGroup("Unit 4B");
        assertThat(post("/api/groups/" + group + "/members", "{\"name\": \"" + "x".repeat(41) + "\"}"))
                .hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void refusesTheSameMemberNameTwiceIgnoringCase() {
        long group = createGroup("Unit 4B");
        assertThat(post("/api/groups/" + group + "/members", "{\"name\": \"Ana\"}")).hasStatus(HttpStatus.CREATED);

        MvcTestResult duplicate = post("/api/groups/" + group + "/members", "{\"name\": \" ana \"}");

        assertThat(duplicate).hasStatus(HttpStatus.CONFLICT);
        assertThat(duplicate).bodyJson().extractingPath("$.title").isEqualTo("Name already in this group");
        assertThat(duplicate)
                .bodyJson()
                .extractingPath("$.detail")
                .isEqualTo("Ana is already in Unit 4B. Use a nickname or last initial to tell them apart.");
    }

    @Test
    void sameNameIsFineInDifferentGroups() {
        long house = createGroup("Unit 4B");
        long trip = createGroup("Siargao 2026");
        assertThat(post("/api/groups/" + house + "/members", "{\"name\": \"Ana\"}")).hasStatus(HttpStatus.CREATED);
        assertThat(post("/api/groups/" + trip + "/members", "{\"name\": \"Ana\"}")).hasStatus(HttpStatus.CREATED);
    }

    @Test
    void returnsProblemDetailsForAnUnknownGroup() {
        assertThat(mvc.get().uri("/api/groups/999"))
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .extractingPath("$.title")
                .isEqualTo("Group not found");
        assertThat(post("/api/groups/999/members", "{\"name\": \"Ana\"}")).hasStatus(HttpStatus.NOT_FOUND);
    }

    @Test
    void rejectsBrokenJson() {
        assertThat(post("/api/groups", "{\"name\": ")).hasStatus(HttpStatus.BAD_REQUEST);
    }

    @Test
    void theDatabaseItselfEnforcesUniqueMemberNames() {
        long group = createGroup("Unit 4B");
        jdbc.update("INSERT INTO members (group_id, name) VALUES (?, 'Carl')", group);

        assertThatThrownBy(() -> jdbc.update("INSERT INTO members (group_id, name) VALUES (?, 'CARL')", group))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
