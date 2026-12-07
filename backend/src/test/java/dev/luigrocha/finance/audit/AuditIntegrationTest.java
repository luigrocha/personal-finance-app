package dev.luigrocha.finance.audit;

import static dev.luigrocha.finance.support.InvitationRequests.acceptRequest;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.luigrocha.finance.space.MemberService;
import dev.luigrocha.finance.space.SpaceRole;
import dev.luigrocha.finance.support.SpaceData;
import dev.luigrocha.finance.user.CurrentUser;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/** Every audited action leaves one metadata-only entry, readable by managers, newest first, paged (ADR 0013). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AuditIntegrationTest {

    static final long ADMIN_USER = 930001L;
    static final long EDITOR_USER = 930002L;
    static final long VIEWER_USER = 930003L;
    static final long INVITEE_USER = 930004L;
    static final long OUTSIDER_USER = 930005L;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MemberService members;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private CurrentUser currentUser;

    private long spaceId;
    private String base;
    private long adminMember;
    private long editorMember;
    private long viewerMember;

    @BeforeEach
    void setUp() throws Exception {
        actAs(1L, null);
        spaceId = id(mvc.perform(post("/api/v1/spaces").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Casa (test)\",\"baseCurrency\":\"BRL\"}")));
        base = "/api/v1/spaces/" + spaceId;
        user(ADMIN_USER, "admin-audit@example.com", "Admin Ejemplo");
        user(EDITOR_USER, "editor-audit@example.com", "Bruno Ejemplo");
        user(VIEWER_USER, "viewer-audit@example.com", "Vera Ejemplo");
        user(INVITEE_USER, "carla-audit@example.com", "Carla Ejemplo");
        user(OUTSIDER_USER, "outsider-audit@example.com", "Outsider (test)");
        adminMember = members.addMember(spaceId, ADMIN_USER, SpaceRole.ADMIN);
        editorMember = members.addMember(spaceId, EDITOR_USER, SpaceRole.EDITOR);
        viewerMember = members.addMember(spaceId, VIEWER_USER, SpaceRole.VIEWER);
    }

    @Test
    void everyAuditedActionIsRecordedWithASpanishSummary() throws Exception {
        SpaceData data = SpaceData.populate(mvc, spaceId); // imports a statement
        ok(mvc.perform(delete(base + "/scheduled-payments/" + data.scheduledPayment())));
        ok(mvc.perform(delete(base + "/trips/" + data.trip())));
        ok(mvc.perform(patch(base).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Hogar (test)\"}")));
        ok(mvc.perform(patch(base + "/members/" + editorMember).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"VIEWER\"}")));
        ok(mvc.perform(patch(base + "/members/" + editorMember).contentType(MediaType.APPLICATION_JSON)
                .content("{\"overrides\":{\"PAYMENTS\":\"EDIT\"}}")));
        ok(mvc.perform(patch(base + "/members/" + editorMember).contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountScope\":\"SELECTED\",\"accountIds\":[" + data.account() + "]}")));
        // no change, no entry
        ok(mvc.perform(patch(base + "/members/" + editorMember).contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"VIEWER\"}")));
        String revoked = invite("dora@example.com");
        ok(mvc.perform(delete(base + "/invitations/" + JsonPath.read(revoked, "$.id"))));
        String link = JsonPath.read(invite("carla-audit@example.com"), "$.link");
        actAs(INVITEE_USER, "carla-audit@example.com");
        ok(mvc.perform(acceptRequest(link.substring(link.lastIndexOf('/') + 1))));
        actAs(1L, null);
        ok(mvc.perform(delete(base + "/members/" + editorMember)));
        actAs(VIEWER_USER, null);
        ok(mvc.perform(delete(base + "/members/" + viewerMember)));

        actAs(1L, null);
        String json = mvc.perform(get(base + "/audit")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<String> actions = JsonPath.read(json, "$[*].action");
        assertThat(actions).containsExactly("MEMBER_LEFT", "MEMBER_REMOVED", "INVITATION_ACCEPTED",
                "INVITATION_CREATED", "INVITATION_REVOKED", "INVITATION_CREATED", "MEMBER_ACCOUNTS_CHANGED",
                "MEMBER_PERMISSIONS_CHANGED", "MEMBER_ROLE_CHANGED", "SPACE_RENAMED", "TRIP_DELETED",
                "SCHEDULED_PAYMENT_DELETED", "STATEMENT_IMPORTED");
        List<String> summaries = JsonPath.read(json, "$[*].summary");
        assertThat(summaries).containsExactly("Salió del espacio", "Quitó a Bruno Ejemplo del espacio",
                "Aceptó la invitación y se unió como Lector", "Invitó a c***@example.com como Lector",
                "Revocó la invitación a d***@example.com", "Invitó a d***@example.com como Lector",
                "Cambió las cuentas visibles de Bruno Ejemplo", "Cambió los permisos por sección de Bruno Ejemplo",
                "Cambió el rol de Bruno Ejemplo de Editor a Lector", "Renombró el espacio a «Hogar (test)»",
                "Eliminó un viaje (#" + data.trip() + ")",
                "Eliminó un pago programado (#" + data.scheduledPayment() + ")",
                "Importó una factura con " + statementCount(data) + " movimientos");
        assertThat((String) JsonPath.read(json, "$[0].actor.displayName")).isEqualTo("Vera Ejemplo");
        assertThat((String) JsonPath.read(json, "$[2].actor.displayName")).isEqualTo("Carla Ejemplo");
        assertThat(((Number) JsonPath.read(json, "$[1].actor.userId")).longValue()).isEqualTo(1L);
        assertThat((String) JsonPath.read(json, "$[12].targetType")).isEqualTo("STATEMENT");

        // metadata only: no amounts, descriptions or full emails in the stored details
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT details FROM audit_event WHERE space_id = ?",
                spaceId);
        assertThat(rows.toString()).doesNotContain("carla-audit@").doesNotContain("dora@")
                .doesNotContain("Rent (test)").doesNotContain("Trip (test)");
    }

    @Test
    void entriesAboutHiddenAccountsAreLeftOut() throws Exception {
        // Security review 2, N3: an admin limited to one account saw imports into the others in the log.
        SpaceData data = SpaceData.populate(mvc, spaceId); // imports a statement into data.account()
        long visible = id(mvc.perform(post(base + "/accounts").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Visible (test)","type":"CREDIT_CARD","institution":"SANTANDER","currency":"BRL"}""")));
        ok(mvc.perform(patch(base + "/members/" + adminMember).contentType(MediaType.APPLICATION_JSON)
                .content("{\"accountScope\":\"SELECTED\",\"accountIds\":[" + visible + "]}")));
        for (int i = 1; i <= 3; i++) { // newer entries, so the import is not on the first page of 2
            ok(mvc.perform(patch(base).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"Nombre " + i + "\"}")));
        }

        String owner = mvc.perform(get(base + "/audit")).andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(owner, "$[*].action")).contains("STATEMENT_IMPORTED");

        actAs(ADMIN_USER, null);
        mvc.perform(get(base + "/statements")).andExpect(status().isOk());
        String admin = mvc.perform(get(base + "/audit")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(admin, "$[*].action")).doesNotContain("STATEMENT_IMPORTED")
                .contains("SPACE_RENAMED", "MEMBER_ACCOUNTS_CHANGED");
        assertThat(admin).doesNotContain("Importó una factura");
        // paging skips the hidden entry and still fills the page from older ones
        String page = mvc.perform(get(base + "/audit").param("limit", "2").param("before",
                        Long.toString(firstIdOf(owner, "MEMBER_ACCOUNTS_CHANGED"))))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<List<String>>read(page, "$[*].action")).doesNotContain("STATEMENT_IMPORTED");
        assertThat(data.account()).isNotEqualTo(visible);
    }

    private static long firstIdOf(String json, String action) {
        List<Number> ids = JsonPath.read(json, "$[?(@.action == '" + action + "')].id");
        return ids.getFirst().longValue();
    }

    @Test
    void onlyManagersReadTheLog() throws Exception {
        actAs(ADMIN_USER, null);
        mvc.perform(get(base + "/audit")).andExpect(status().isOk());
        actAs(EDITOR_USER, null);
        mvc.perform(get(base + "/audit")).andExpect(status().isForbidden());
        actAs(VIEWER_USER, null);
        mvc.perform(get(base + "/audit")).andExpect(status().isForbidden());
        actAs(OUTSIDER_USER, null);
        mvc.perform(get(base + "/audit")).andExpect(status().isNotFound());
    }

    @Test
    void pagesWithLimitAndBefore() throws Exception {
        for (int i = 1; i <= 5; i++) {
            ok(mvc.perform(patch(base).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"Nombre " + i + "\"}")));
        }
        String first = mvc.perform(get(base + "/audit").param("limit", "2"))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].summary").value("Renombró el espacio a «Nombre 5»"))
                .andReturn().getResponse().getContentAsString();
        long last = ((Number) JsonPath.read(first, "$[1].id")).longValue();
        mvc.perform(get(base + "/audit").param("limit", "2").param("before", Long.toString(last)))
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].summary").value("Renombró el espacio a «Nombre 3»"))
                .andExpect(jsonPath("$[1].summary").value("Renombró el espacio a «Nombre 2»"));
        mvc.perform(get(base + "/audit").param("limit", "500")).andExpect(jsonPath("$", hasSize(5)));
        // another space's log is not reachable through this one
        long other = id(mvc.perform(post("/api/v1/spaces").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Otro (test)\",\"baseCurrency\":\"BRL\"}")));
        mvc.perform(get("/api/v1/spaces/" + other + "/audit")).andExpect(jsonPath("$", hasSize(0)));
    }

    private int statementCount(SpaceData data) {
        return jdbc.queryForObject("SELECT transaction_count FROM statement WHERE id = ?", Integer.class,
                data.statement());
    }

    private String invite(String email) throws Exception {
        return mvc.perform(post(base + "/invitations").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"role\":\"VIEWER\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private static void ok(ResultActions result) throws Exception {
        result.andExpect(status().is2xxSuccessful());
    }

    private void actAs(Long userId, String verifiedEmail) {
        when(currentUser.id()).thenReturn(userId);
        when(currentUser.verifiedEmail()).thenReturn(Optional.ofNullable(verifiedEmail));
    }

    private void user(long id, String email, String name) {
        jdbc.update("INSERT INTO app_user (id, name, email, base_currency) VALUES (?, ?, ?, 'BRL')", id, name, email);
    }

    private static long id(ResultActions result) throws Exception {
        return ((Number) JsonPath.read(result.andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString(), "$.id")).longValue();
    }
}
