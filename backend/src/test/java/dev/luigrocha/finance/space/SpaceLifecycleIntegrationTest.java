package dev.luigrocha.finance.space;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.luigrocha.finance.support.SpaceData;
import dev.luigrocha.finance.user.CurrentUser;
import dev.luigrocha.finance.user.UserSignedUp;
import java.time.Instant;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Spaces API on H2: create, rename, list, delete with cascade, owner-only rules and personal space on sign-up. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SpaceLifecycleIntegrationTest {

    private static final long OWNER = 1L;
    private static final long OTHER = 900002L;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SpaceService spaces;

    @Autowired
    private SpaceMemberRepository members;

    @Autowired
    private ApplicationEventPublisher events;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private CurrentUser currentUser;

    @BeforeEach
    void setUp() {
        jdbc.update("INSERT INTO app_user (id, name, email, base_currency) VALUES (?, 'Other (test)', "
                + "'other@example.com', 'BRL')", OTHER);
        when(currentUser.id()).thenReturn(OWNER);
    }

    @Test
    void createRenameAndList() throws Exception {
        long id = createShared("Casa (test)");
        mvc.perform(get("/api/v1/spaces")).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].personal").value(true))   // personal first
                .andExpect(jsonPath("$[1].id").value(id))
                .andExpect(jsonPath("$[1].name").value("Casa (test)"))
                .andExpect(jsonPath("$[1].role").value("OWNER"));
        mvc.perform(get("/api/v1/spaces/" + id + "/category-rules"))
                .andExpect(jsonPath("$", hasSize(12))); // default rules copied on creation
        mvc.perform(patch("/api/v1/spaces/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"  Casa renamed  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Casa renamed"));
        mvc.perform(get("/api/v1/spaces/" + id)).andExpect(jsonPath("$.name").value("Casa renamed"))
                .andExpect(jsonPath("$.baseCurrency").value("USD"));
        mvc.perform(post("/api/v1/spaces").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\" \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deletingASharedSpaceDeletesAllItsDataAndNothingElse() throws Exception {
        Long personal = spaces.personalSpaceOf(OWNER);
        SpaceData mine = SpaceData.populate(mvc, personal);
        long shared = createShared("Casa (test)");
        SpaceData data = SpaceData.populate(mvc, shared);
        Map<String, Integer> personalBefore = rowsOf(personal, mine.account());
        assertThat(rowsOf(shared, data.account()).values()).allMatch(n -> n > 0);

        mvc.perform(delete("/api/v1/spaces/" + shared)).andExpect(status().isNoContent());

        assertThat(rowsOf(shared, data.account()).values()).allMatch(n -> n == 0);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM space WHERE id = ?", Integer.class, shared)).isZero();
        assertThat(rowsOf(personal, mine.account())).isEqualTo(personalBefore);
        mvc.perform(get("/api/v1/spaces/" + shared)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/spaces/" + shared + "/accounts")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/spaces/" + personal + "/assets")).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void thePersonalSpaceCannotBeDeleted() throws Exception {
        mvc.perform(delete("/api/v1/spaces/" + spaces.personalSpaceOf(OWNER))).andExpect(status().isConflict());
    }

    @Test
    void onlyTheOwnerDeletesAndOnlyOwnersOrAdminsRename() throws Exception {
        long shared = createShared("Casa (test)");
        members.save(new SpaceMember(shared, OTHER, SpaceRole.EDITOR, Instant.now()));
        when(currentUser.id()).thenReturn(OTHER);

        mvc.perform(get("/api/v1/spaces/" + shared)).andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("EDITOR"));
        mvc.perform(get("/api/v1/spaces/" + shared + "/accounts")).andExpect(status().isOk());
        mvc.perform(delete("/api/v1/spaces/" + shared)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/spaces/" + shared).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"x\"}")).andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM space WHERE id = ?", Integer.class, shared)).isOne();
    }

    @Test
    void signingUpCreatesOnePersonalSpace() {
        events.publishEvent(new UserSignedUp(OTHER));
        events.publishEvent(new UserSignedUp(OTHER));

        assertThat(spaces.spacesOf(OTHER)).singleElement().satisfies(s -> {
            assertThat(s.personal()).isTrue();
            assertThat(s.name()).isEqualTo("Personal");
            assertThat(s.role()).isEqualTo(SpaceRole.OWNER);
        });
        Long id = spaces.spacesOf(OTHER).getFirst().id();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM category_rule WHERE space_id = ?", Integer.class, id))
                .isEqualTo(12);
    }

    private long createShared(String name) throws Exception {
        String json = mvc.perform(post("/api/v1/spaces").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"baseCurrency\":\"USD\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.personal").value(false))
                .andExpect(jsonPath("$.role").value("OWNER"))
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    /** Rows of every table that belong to a space (directly or through its account / trips). */
    private Map<String, Integer> rowsOf(long spaceId, long accountId) {
        Map<String, Integer> rows = new TreeMap<>();
        for (String table : new String[] {"account", "asset", "budget", "category_rule", "payment_record",
            "recurring_decision", "savings_goal", "scheduled_payment", "trip", "space_member"}) {
            rows.put(table, jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE space_id = ?",
                    Integer.class, spaceId));
        }
        rows.put("statement", jdbc.queryForObject("SELECT COUNT(*) FROM statement WHERE account_id = ?",
                Integer.class, accountId));
        rows.put("financial_transaction", jdbc.queryForObject(
                "SELECT COUNT(*) FROM financial_transaction WHERE account_id = ?", Integer.class, accountId));
        rows.put("trip_budget_line", jdbc.queryForObject("SELECT COUNT(*) FROM trip_budget_line l JOIN trip t "
                + "ON t.id = l.trip_id WHERE t.space_id = ?", Integer.class, spaceId));
        rows.put("trip_expense", jdbc.queryForObject("SELECT COUNT(*) FROM trip_expense e JOIN trip t "
                + "ON t.id = e.trip_id WHERE t.space_id = ?", Integer.class, spaceId));
        return rows;
    }
}
