package dev.luigrocha.finance.space;

import static dev.luigrocha.finance.space.SpaceRole.ADMIN;
import static dev.luigrocha.finance.space.SpaceRole.EDITOR;
import static dev.luigrocha.finance.space.SpaceRole.OWNER;
import static dev.luigrocha.finance.space.SpaceRole.VIEWER;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.luigrocha.finance.support.Fixtures;
import dev.luigrocha.finance.support.SpaceData;
import dev.luigrocha.finance.support.SpaceTeam;
import dev.luigrocha.finance.support.TestPdfs;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Overrides, account scope and the member-management invariants of ADR 0011, end to end on H2. All names and amounts
 * are invented.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MemberPermissionsIntegrationTest {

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
    private String base;

    @BeforeEach
    void setUp() throws Exception {
        team = SpaceTeam.create(jdbc, spaces, members);
        base = team.base();
        actAs(OWNER);
        data = SpaceData.populate(mvc, team.spaceId());
    }

    @Nested
    class Overrides {

        @Test
        void viewerWithPaymentsEditCanPayButNotRecategorize() throws Exception {
            actAs(VIEWER);
            ResultActions before = perform(post(base + "/scheduled-payments/" + data.scheduledPayment() + "/pay")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"period\":\"2030-01\"}"));
            before.andExpect(status().isForbidden());

            actAs(OWNER);
            updateMember(VIEWER, "{\"overrides\":{\"PAYMENTS\":\"EDIT\"}}").andExpect(status().isOk())
                    .andExpect(jsonPath("$.overrides.PAYMENTS").value("EDIT"))
                    .andExpect(jsonPath("$.effective.PAYMENTS").value("EDIT"))
                    .andExpect(jsonPath("$.effective.TRANSACTIONS").value("VIEW"));

            actAs(VIEWER);
            perform(post(base + "/scheduled-payments/" + data.scheduledPayment() + "/pay")
                    .contentType(MediaType.APPLICATION_JSON).content("{\"period\":\"2030-01\"}"))
                    .andExpect(status().isCreated());
            perform(patch(base + "/transactions/" + data.transaction()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"category\":\"HEALTH\"}")).andExpect(status().isForbidden());
            perform(get(base + "/me")).andExpect(jsonPath("$.role").value("VIEWER"))
                    .andExpect(jsonPath("$.effective.PAYMENTS").value("EDIT"))
                    .andExpect(jsonPath("$.effective.IMPORT").value("NONE"))
                    .andExpect(jsonPath("$.accountScope").value("ALL"));
        }

        @Test
        void overridesCanAlsoLowerAndAreDroppedWhenEqualToTheRole() throws Exception {
            updateMember(EDITOR, "{\"overrides\":{\"PLANNING\":\"NONE\",\"BUDGETS\":\"EDIT\"}}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.overrides.PLANNING").value("NONE"))
                    .andExpect(jsonPath("$.overrides.BUDGETS").doesNotExist()); // EDITOR already has EDIT
            actAs(EDITOR);
            perform(get(base + "/trips")).andExpect(status().isForbidden());
            perform(get(base + "/recurring")).andExpect(status().isForbidden());
        }

        @Test
        void membersSectionCannotBeOverridden() throws Exception {
            updateMember(VIEWER, "{\"overrides\":{\"MEMBERS\":\"VIEW\"}}").andExpect(status().isBadRequest());
        }

        @Test
        void nobodyGrantsMoreThanTheyHave() throws Exception {
            updateMember(ADMIN, "{\"overrides\":{\"ASSETS\":\"VIEW\"}}").andExpect(status().isOk());
            actAs(ADMIN);
            updateMember(VIEWER, "{\"overrides\":{\"ASSETS\":\"EDIT\"}}").andExpect(status().isForbidden());
            updateMember(VIEWER, "{\"role\":\"OWNER\"}").andExpect(status().isForbidden());
            updateMember(VIEWER, "{\"overrides\":{\"PAYMENTS\":\"EDIT\"}}").andExpect(status().isOk());
        }

        /** Security review #2: an admin restricted by an owner cannot lift the restriction by clearing overrides. */
        @Test
        void aRestrictedAdminCannotClearItsOwnOverrides() throws Exception {
            updateMember(ADMIN, "{\"overrides\":{\"ASSETS\":\"NONE\",\"TRANSACTIONS\":\"VIEW\"}}")
                    .andExpect(status().isOk());
            actAs(ADMIN);
            updateMember(ADMIN, "{\"overrides\":{}}").andExpect(status().isForbidden());
            updateMember(ADMIN, "{\"accountScope\":\"ALL\"}").andExpect(status().isForbidden());
            perform(get(base + "/goals")).andExpect(status().isForbidden());
            perform(get(base + "/me")).andExpect(jsonPath("$.effective.ASSETS").value("NONE"))
                    .andExpect(jsonPath("$.effective.TRANSACTIONS").value("VIEW"));
        }

        @Test
        void anAdminNeverLeavesSomeoneAboveItselfEvenIndirectly() throws Exception {
            updateMember(EDITOR, "{\"overrides\":{\"ASSETS\":\"NONE\"}}").andExpect(status().isOk());
            updateMember(ADMIN, "{\"overrides\":{\"ASSETS\":\"NONE\"}}").andExpect(status().isOk());
            actAs(ADMIN);
            // removing the owner's restriction would give the editor ASSETS VIEW, more than the admin's NONE
            updateMember(EDITOR, "{\"overrides\":{}}").andExpect(status().isForbidden());
            // a role change: VIEWER -> EDITOR gives ASSETS VIEW
            updateMember(VIEWER, "{\"role\":\"EDITOR\"}").andExpect(status().isForbidden());
            // a direct override above the admin's own level
            updateMember(EDITOR, "{\"overrides\":{\"ASSETS\":\"VIEW\"}}").andExpect(status().isForbidden());
            // within its levels it still manages the editor
            updateMember(EDITOR, "{\"overrides\":{\"ASSETS\":\"NONE\",\"PLANNING\":\"VIEW\"}}")
                    .andExpect(status().isOk());
            actAs(OWNER);
            perform(get(base + "/members")).andExpect(jsonPath("$[?(@.role=='EDITOR')].effective.ASSETS")
                    .value(org.hamcrest.Matchers.contains("NONE")));
        }

        @Test
        void anOwnerStillEditsItself() throws Exception {
            updateMember(ADMIN, "{\"role\":\"OWNER\"}").andExpect(status().isOk());
            updateMember(OWNER, "{\"role\":\"ADMIN\"}").andExpect(status().isOk()); // steps down: another owner exists
        }
    }

    @Nested
    class AccountScope {

        private long otherAccount;
        private long otherTransaction;

        @BeforeEach
        void secondAccountWithItsOwnStatement() throws Exception {
            otherAccount = id(perform(post(base + "/accounts").contentType(MediaType.APPLICATION_JSON).content("""
                    {"name":"Other card (test)","type":"CREDIT_CARD","institution":"SANTANDER","currency":"BRL"}""")));
            perform(multipart(base + "/statements/import")
                    .file(new MockMultipartFile("file", "s.pdf", MediaType.APPLICATION_PDF_VALUE,
                            TestPdfs.fromText(Fixtures.text("santander-multicard-2026-12.txt"))))
                    .param("institution", "SANTANDER").param("accountId", Long.toString(otherAccount)))
                    .andExpect(status().isCreated());
            String json = perform(get(base + "/transactions").param("accountId", Long.toString(otherAccount)))
                    .andReturn().getResponse().getContentAsString();
            otherTransaction = ((Number) JsonPath.read(json, "$[0].id")).longValue();
            updateMember(EDITOR, "{\"accountScope\":\"SELECTED\",\"accountIds\":[" + data.account() + "]}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.accountScope").value("SELECTED"))
                    .andExpect(jsonPath("$.accountIds", hasSize(1)));
        }

        @Test
        void readsOnlyShowTheVisibleAccounts() throws Exception {
            actAs(EDITOR);
            perform(get(base + "/accounts")).andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].id").value(data.account()));
            perform(get(base + "/transactions")).andExpect(status().isOk())
                    .andExpect(jsonPath("$[*].accountId", everyItem(is((int) data.account()))));
            perform(get(base + "/transactions").param("accountId", Long.toString(otherAccount)))
                    .andExpect(jsonPath("$", hasSize(0)));
            perform(get(base + "/statements")).andExpect(jsonPath("$", hasSize(1)));
            perform(get(base + "/me")).andExpect(jsonPath("$.accountScope").value("SELECTED"))
                    .andExpect(jsonPath("$.accountIds[0]").value(data.account()));
        }

        @Test
        void dashboardTotalsOnlyCountTheVisibleAccounts() throws Exception {
            BigDecimal ownerExpenses = expenses();
            actAs(EDITOR);
            BigDecimal editorExpenses = expenses();
            assertThat(editorExpenses).isPositive().isLessThan(ownerExpenses);

            // another member limited to the same account sees exactly the same totals, whatever the role
            actAs(OWNER);
            updateMember(VIEWER, "{\"accountScope\":\"SELECTED\",\"accountIds\":[" + data.account() + "]}")
                    .andExpect(status().isOk());
            actAs(VIEWER);
            assertThat(expenses()).isEqualByComparingTo(editorExpenses);
            // and the review count only counts the visible movements
            String all = perform(get(base + "/transactions/review/count")).andReturn().getResponse()
                    .getContentAsString();
            actAs(OWNER);
            String owner = perform(get(base + "/transactions/review/count")).andReturn().getResponse()
                    .getContentAsString();
            assertThat(((Number) JsonPath.read(all, "$.pending")).intValue())
                    .isLessThan(((Number) JsonPath.read(owner, "$.pending")).intValue());
        }

        @Test
        void writesThatNameAHiddenAccountAre404() throws Exception {
            actAs(EDITOR);
            perform(patch(base + "/transactions/" + otherTransaction).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"category\":\"HEALTH\"}")).andExpect(status().isNotFound());
            perform(post(base + "/transactions/review").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"ids\":[" + otherTransaction + "]}")).andExpect(status().isNotFound());
            perform(multipart(base + "/statements/import")
                    .file(new MockMultipartFile("file", "s.pdf", MediaType.APPLICATION_PDF_VALUE, new byte[] {1}))
                    .param("institution", "SANTANDER").param("accountId", Long.toString(otherAccount)))
                    .andExpect(status().isNotFound());
            perform(post(base + "/scheduled-payments").contentType(MediaType.APPLICATION_JSON).content("""
                    {"name":"x","dayOfMonth":1,"amount":1.00,"currency":"BRL","type":"CARD_BILL","accountId":%d}"""
                    .formatted(otherAccount))).andExpect(status().isNotFound());
            // the visible one still works
            perform(patch(base + "/transactions/" + data.transaction()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"category\":\"HEALTH\"}")).andExpect(status().isOk());
        }

        @Test
        void paymentsChargedToAHiddenAccountAreHiddenToo() throws Exception {
            long cardBill = id(perform(post(base + "/scheduled-payments").contentType(MediaType.APPLICATION_JSON)
                    .content("""
                    {"name":"Card bill (test)","dayOfMonth":10,"amount":50.00,"currency":"BRL","type":"CARD_BILL",
                     "accountId":%d}""".formatted(otherAccount))));
            actAs(EDITOR);
            perform(get(base + "/scheduled-payments")).andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].id").value(data.scheduledPayment()));
            perform(post(base + "/scheduled-payments/" + cardBill + "/pay")).andExpect(status().isNotFound());
            perform(delete(base + "/scheduled-payments/" + cardBill)).andExpect(status().isNotFound());
            perform(get(base + "/dashboard/projection")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.events[*].scheduledPaymentId", everyItem(is((int) data.scheduledPayment()))));
        }

        @Test
        void aMemberCannotWidenTheScopeBeyondTheirOwn() throws Exception {
            updateMember(ADMIN, "{\"accountScope\":\"SELECTED\",\"accountIds\":[" + data.account() + "]}")
                    .andExpect(status().isOk());
            actAs(ADMIN);
            updateMember(VIEWER, "{\"accountScope\":\"ALL\"}").andExpect(status().isForbidden());
            updateMember(VIEWER, "{\"accountScope\":\"SELECTED\",\"accountIds\":[" + otherAccount + "]}")
                    .andExpect(status().isNotFound());
            updateMember(VIEWER, "{\"accountScope\":\"SELECTED\",\"accountIds\":[" + data.account() + "]}")
                    .andExpect(status().isOk());
            // an account the restricted admin creates joins their selection
            long created = id(perform(post(base + "/accounts").contentType(MediaType.APPLICATION_JSON).content("""
                    {"name":"New (test)","type":"CHECKING","institution":"NUBANK","currency":"BRL"}""")));
            perform(get(base + "/accounts")).andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[1].id").value(created));
        }

        @Test
        void accountsOfAnotherSpaceCannotBeSelected() throws Exception {
            Long otherSpace = spaces.personalSpaceOf(team.user(VIEWER));
            actAs(VIEWER);
            long foreign = id(perform(post("/api/v1/spaces/" + otherSpace + "/accounts")
                    .contentType(MediaType.APPLICATION_JSON).content("""
                    {"name":"Foreign (test)","type":"CHECKING","institution":"NUBANK","currency":"BRL"}""")));
            actAs(OWNER);
            updateMember(EDITOR, "{\"accountScope\":\"SELECTED\",\"accountIds\":[" + foreign + "]}")
                    .andExpect(status().isNotFound());
        }

        private BigDecimal expenses() throws Exception {
            String json = perform(get(base + "/dashboard/month").param("month", "2026-12"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            return new BigDecimal(JsonPath.read(json, "$.expenses").toString());
        }
    }

    @Nested
    class Invariants {

        @Test
        void theLastOwnerCanNeitherStepDownNorLeave() throws Exception {
            updateMember(OWNER, "{\"role\":\"ADMIN\"}").andExpect(status().isConflict());
            perform(delete(base + "/members/" + team.member(OWNER))).andExpect(status().isConflict());

            updateMember(ADMIN, "{\"role\":\"OWNER\"}").andExpect(status().isOk());
            perform(delete(base + "/members/" + team.member(OWNER))).andExpect(status().isNoContent());
            perform(get(base + "/accounts")).andExpect(status().isNotFound()); // next request: no longer a member
        }

        @Test
        void anAdminNeverTouchesAnOwner() throws Exception {
            actAs(ADMIN);
            updateMember(OWNER, "{\"overrides\":{\"ASSETS\":\"VIEW\"}}").andExpect(status().isForbidden());
            updateMember(OWNER, "{\"role\":\"VIEWER\"}").andExpect(status().isForbidden());
            perform(delete(base + "/members/" + team.member(OWNER))).andExpect(status().isForbidden());
            // but manages everyone else
            updateMember(EDITOR, "{\"role\":\"VIEWER\"}").andExpect(status().isOk());
            perform(delete(base + "/members/" + team.member(VIEWER))).andExpect(status().isNoContent());
        }

        @Test
        void anOwnerAlwaysHasFullAccess() throws Exception {
            updateMember(OWNER, "{\"overrides\":{\"ASSETS\":\"VIEW\"}}").andExpect(status().isBadRequest());
            updateMember(OWNER, "{\"accountScope\":\"SELECTED\",\"accountIds\":[]}")
                    .andExpect(status().isBadRequest());
        }

        @Test
        void membersWithoutTheMembersSectionCanOnlyLeave() throws Exception {
            actAs(EDITOR);
            perform(get(base + "/members")).andExpect(status().isForbidden());
            updateMember(VIEWER, "{\"role\":\"EDITOR\"}").andExpect(status().isForbidden());
            perform(delete(base + "/members/" + team.member(VIEWER))).andExpect(status().isForbidden());
            perform(delete(base + "/members/" + team.member(EDITOR))).andExpect(status().isNoContent());
            perform(get(base)).andExpect(status().isNotFound());
        }

        @Test
        void aRoleChangeAppliesOnTheNextRequest() throws Exception {
            actAs(EDITOR);
            perform(get(base + "/me")).andExpect(jsonPath("$.effective.PAYMENTS").value("EDIT"));
            actAs(OWNER);
            updateMember(EDITOR, "{\"role\":\"VIEWER\"}").andExpect(status().isOk())
                    .andExpect(jsonPath("$.role").value("VIEWER"));
            actAs(EDITOR);
            perform(post(base + "/scheduled-payments").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"x\",\"dayOfMonth\":1,\"amount\":1.00,\"currency\":\"BRL\",\"type\":\"RENT\"}"))
                    .andExpect(status().isForbidden());
        }

        @Test
        void unknownMembersAndMembersOfAnotherSpaceAre404() throws Exception {
            Long otherSpace = spaces.personalSpaceOf(team.user(VIEWER));
            Long foreignMember = jdbc.queryForObject("SELECT id FROM space_member WHERE space_id = ?", Long.class,
                    otherSpace);
            perform(patch(base + "/members/" + foreignMember).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"role\":\"VIEWER\"}")).andExpect(status().isNotFound());
            perform(delete(base + "/members/999999")).andExpect(status().isNotFound());
        }

        @Test
        void listShowsEveryMemberWithProfileAndEffectivePermissions() throws Exception {
            updateMember(VIEWER, "{\"overrides\":{\"PAYMENTS\":\"EDIT\"}}").andExpect(status().isOk());
            perform(get(base + "/members")).andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(4)))
                    .andExpect(jsonPath("$[0].role").value("OWNER"))
                    .andExpect(jsonPath("$[3].role").value("VIEWER"))
                    .andExpect(jsonPath("$[3].email").value("viewer@example.com"))
                    .andExpect(jsonPath("$[3].displayName").value("Viewer (test)"))
                    .andExpect(jsonPath("$[3].overrides.PAYMENTS").value("EDIT"))
                    .andExpect(jsonPath("$[3].effective.MEMBERS").value("NONE"))
                    .andExpect(jsonPath("$[3].effective.PAYMENTS").value("EDIT"))
                    .andExpect(jsonPath("$[3].accountScope").value("ALL"))
                    .andExpect(jsonPath("$[3].accountIds", hasSize(0)));
        }
    }

    private ResultActions updateMember(SpaceRole target, String body) throws Exception {
        return perform(patch(base + "/members/" + team.member(target)).contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request);
    }

    private static long id(ResultActions result) throws Exception {
        String json = result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }

    private void actAs(SpaceRole role) {
        when(currentUser.id()).thenReturn(team.user(role));
    }
}
