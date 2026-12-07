package dev.luigrocha.finance.space;

import static dev.luigrocha.finance.space.AccessLevel.EDIT;
import static dev.luigrocha.finance.space.AccessLevel.NONE;
import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import dev.luigrocha.finance.support.Fixtures;
import dev.luigrocha.finance.support.SpaceData;
import dev.luigrocha.finance.support.SpaceTeam;
import dev.luigrocha.finance.support.TestPdfs;
import dev.luigrocha.finance.user.CurrentUser;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * The role table of ADR 0011, end to end on H2 (real filter chain and interceptors): for every role and section, a
 * read endpoint and a write endpoint of that section answer 2xx when the role's default allows it and 403 otherwise.
 * The expected table is written out here on purpose, independently of {@link SpaceRole}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PermissionMatrixIntegrationTest {

    /** Role defaults from the approved plan: OWNER, ADMIN, EDITOR, VIEWER. */
    private static final Map<Section, AccessLevel[]> TABLE = Map.of(
            Section.DASHBOARD, new AccessLevel[] {VIEW, VIEW, VIEW, VIEW},
            Section.TRANSACTIONS, new AccessLevel[] {EDIT, EDIT, EDIT, VIEW},
            Section.IMPORT, new AccessLevel[] {EDIT, EDIT, EDIT, NONE},
            Section.BUDGETS, new AccessLevel[] {EDIT, EDIT, EDIT, VIEW},
            Section.PAYMENTS, new AccessLevel[] {EDIT, EDIT, EDIT, VIEW},
            Section.ASSETS, new AccessLevel[] {EDIT, EDIT, VIEW, VIEW},
            Section.PLANNING, new AccessLevel[] {EDIT, EDIT, EDIT, VIEW},
            Section.ACCOUNTS, new AccessLevel[] {EDIT, EDIT, NONE, NONE},
            Section.MEMBERS, new AccessLevel[] {EDIT, EDIT, NONE, NONE});

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SpaceService spaces;

    @Autowired
    private MemberService members;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private CurrentUser currentUser;

    private SpaceTeam team;
    private SpaceData data;

    @BeforeEach
    void setUp() throws Exception {
        team = SpaceTeam.create(jdbc, spaces, members);
        actAs(SpaceRole.OWNER);
        data = SpaceData.populate(mvc, team.spaceId());
    }

    static Stream<Arguments> roleAndSection() {
        List<Arguments> args = new ArrayList<>();
        for (SpaceRole role : SpaceRole.values()) {
            for (Section section : Section.values()) {
                args.add(Arguments.of(role, section));
            }
        }
        return args.stream();
    }

    @ParameterizedTest(name = "{0} on {1}")
    @MethodSource("roleAndSection")
    void roleDefaultsAreEnforced(SpaceRole role, Section section) throws Exception {
        AccessLevel expected = TABLE.get(section)[role.ordinal()];
        actAs(role);
        MockHttpServletRequestBuilder read = READS.get(section) == null ? null
                : READS.get(section).apply(team, data);
        if (read != null) {
            // The accounts list feeds every filter: anyone who sees some section reads it (restricted to their
            // visible accounts); ACCOUNTS itself only governs writes.
            boolean canRead = section == Section.ACCOUNTS || expected.atLeast(VIEW);
            assertStatus(read, canRead, role + " reading " + section);
        }
        if (section == Section.ASSETS) {
            // Asset values have no supporting read (security review #3): DASHBOARD or PAYMENTS is not enough.
            assertStatus(get(team.base() + "/assets"), expected.atLeast(VIEW), role + " reading the asset list");
        }
        MockHttpServletRequestBuilder write = WRITES.get(section) == null ? null
                : WRITES.get(section).apply(team, data);
        if (write != null) {
            assertStatus(write, expected.atLeast(EDIT), role + " writing " + section);
        }
    }

    @Test
    void tableCoversEverySectionAndTheRoleEnumAgrees() {
        assertThat(TABLE).containsOnlyKeys(Section.values());
        for (SpaceRole role : SpaceRole.values()) {
            for (Section s : Section.values()) {
                assertThat(role.defaultLevel(s)).as(role + " " + s).isEqualTo(TABLE.get(s)[role.ordinal()]);
            }
        }
    }

    @Test
    void spaceSettingsFollowMembersAndOwnership() throws Exception {
        for (SpaceRole role : SpaceRole.values()) {
            actAs(role);
            assertStatus(get(team.base()), true, role + " reading the space");
            assertStatus(get(team.base() + "/me"), true, role + " reading its permissions");
            assertStatus(patch(team.base()).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Renamed\"}"),
                    role.managesMembers(), role + " renaming the space");
        }
    }

    private void assertStatus(MockHttpServletRequestBuilder request, boolean allowed, String what) throws Exception {
        MvcResult result = mvc.perform(request).andReturn();
        int status = result.getResponse().getStatus();
        if (allowed) {
            assertThat(status).as(what + ": " + result.getResponse().getContentAsString()).isBetween(200, 299);
        } else {
            assertThat(status).as(what).isEqualTo(403);
            assertThat(result.getResponse().getContentType()).as(what).startsWith("application/problem+json");
        }
    }

    private void actAs(SpaceRole role) {
        when(currentUser.id()).thenReturn(team.user(role));
    }

    private static final Map<Section, BiFunction<SpaceTeam, SpaceData, MockHttpServletRequestBuilder>> READS = Map.of(
            Section.DASHBOARD, (t, d) -> get(t.base() + "/dashboard/trend"),
            Section.TRANSACTIONS, (t, d) -> get(t.base() + "/transactions"),
            Section.BUDGETS, (t, d) -> get(t.base() + "/budgets"),
            Section.PAYMENTS, (t, d) -> get(t.base() + "/payment-records"),
            Section.ASSETS, (t, d) -> get(t.base() + "/goals"),
            Section.PLANNING, (t, d) -> get(t.base() + "/trips"),
            Section.ACCOUNTS, (t, d) -> get(t.base() + "/accounts"),
            Section.MEMBERS, (t, d) -> get(t.base() + "/members"));
    // IMPORT has no read of its own: the statement list is also readable with TRANSACTIONS.

    private static final Map<Section, BiFunction<SpaceTeam, SpaceData, MockHttpServletRequestBuilder>> WRITES = Map.of(
            Section.TRANSACTIONS, (t, d) -> post(t.base() + "/transactions/review")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[" + d.transaction() + "]}"),
            Section.IMPORT, (t, d) -> multipart(t.base() + "/statements/import")
                    .file(new MockMultipartFile("file", "statement.pdf", MediaType.APPLICATION_PDF_VALUE,
                            TestPdfs.fromText(Fixtures.text("santander-multicard-2026-12.txt"))))
                    .param("institution", "SANTANDER").param("accountId", Long.toString(d.account())),
            Section.BUDGETS, (t, d) -> put(t.base() + "/budgets/HEALTH").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"monthlyLimit\":10.00}"),
            Section.PAYMENTS, (t, d) -> post(t.base() + "/scheduled-payments").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"x\",\"dayOfMonth\":1,\"amount\":1.00,\"currency\":\"BRL\",\"type\":\"RENT\"}"),
            Section.ASSETS, (t, d) -> post(t.base() + "/assets").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"x\",\"type\":\"CASH\",\"currency\":\"BRL\",\"value\":1.00,"
                            + "\"liquidity\":\"HIGH\"}"),
            Section.PLANNING, (t, d) -> post(t.base() + "/trips").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"x\",\"startDate\":\"2026-12-01\",\"endDate\":\"2026-12-02\","
                            + "\"currency\":\"USD\",\"lines\":[{\"name\":\"x\",\"limit\":1.00}]}"),
            Section.ACCOUNTS, (t, d) -> post(t.base() + "/accounts").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"x\",\"type\":\"CREDIT_CARD\",\"institution\":\"NUBANK\","
                            + "\"currency\":\"BRL\"}"),
            Section.MEMBERS, (t, d) -> patch(t.base() + "/members/" + t.member(SpaceRole.VIEWER))
                    .contentType(MediaType.APPLICATION_JSON).content("{\"overrides\":{}}"));
    // DASHBOARD is read-only.
}
