package dev.luigrocha.finance.space;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.support.SpaceData;
import dev.luigrocha.finance.user.CurrentUser;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tenancy, end to end on H2: user B (member only of space B) tries every endpoint against space A and against A's
 * ids inside B. Everything is 404, B's lists never show A's rows, and A's data is left untouched.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CrossSpaceAccessIntegrationTest {

    private static final long USER_A = 1L;
    private static final long USER_B = 900001L;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SpaceService spaces;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private CurrentUser currentUser;

    private Long spaceA;
    private Long spaceB;
    private SpaceData a;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("INSERT INTO app_user (id, name, email, base_currency) VALUES (?, 'User B (test)', "
                + "'b@example.com', 'BRL')", USER_B);
        spaceA = spaces.personalSpaceOf(USER_A);
        spaceB = spaces.personalSpaceOf(USER_B);
        actAs(USER_A);
        a = SpaceData.populate(mvc, spaceA);
        actAs(USER_B);
    }

    @Test
    void everyEndpointOfAnotherSpaceIs404() throws Exception {
        List<MockHttpServletRequestBuilder> requests = everyEndpoint("/api/v1/spaces/" + spaceA, a);
        assertThat(requests).hasSizeGreaterThan(35);
        for (MockHttpServletRequestBuilder request : requests) {
            mvc.perform(request).andExpect(status().isNotFound());
        }
        assertSpaceAUntouched();
    }

    @Test
    void unknownOrMalformedSpacesAre404Too() throws Exception {
        mvc.perform(get("/api/v1/spaces/999999/accounts")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/spaces/abc/accounts")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/spaces/999999")).andExpect(status().isNotFound());
    }

    @Test
    void idsOfAnotherSpaceAre404InsideMySpace() throws Exception {
        String b = "/api/v1/spaces/" + spaceB;
        List<MockHttpServletRequestBuilder> requests = List.of(
                put(b + "/assets/" + a.asset()).contentType(MediaType.APPLICATION_JSON).content(ASSET),
                delete(b + "/assets/" + a.asset()),
                put(b + "/goals/" + a.goal()).contentType(MediaType.APPLICATION_JSON).content(GOAL),
                delete(b + "/goals/" + a.goal()),
                post(b + "/goals/" + a.goal() + "/contributions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10.00}"),
                // a goal of mine linked to A's asset
                post(b + "/goals").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"x","kind":"SAVINGS","currency":"BRL","targetAmount":10.00,"assetId":%d}"""
                        .formatted(a.asset())),
                put(b + "/scheduled-payments/" + a.scheduledPayment()).contentType(MediaType.APPLICATION_JSON)
                        .content(PAYMENT),
                delete(b + "/scheduled-payments/" + a.scheduledPayment()),
                post(b + "/scheduled-payments/" + a.scheduledPayment() + "/pay"),
                // a payment of mine charged to A's card
                post(b + "/scheduled-payments").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"x","dayOfMonth":1,"amount":1.00,"currency":"BRL","type":"RENT","accountId":%d}"""
                        .formatted(a.account())),
                delete(b + "/payment-records/" + a.paymentRecord()),
                patch(b + "/transactions/" + a.transaction()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"HEALTH\"}"),
                post(b + "/transactions/review").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[" + a.transaction() + "]}"),
                get(b + "/statements").param("accountId", Long.toString(a.account())),
                multipart(b + "/statements/import").file(pdf()).param("institution", "SANTANDER")
                        .param("accountId", Long.toString(a.account())),
                put(b + "/trips/" + a.trip()).contentType(MediaType.APPLICATION_JSON).content(TRIP),
                delete(b + "/trips/" + a.trip()),
                get(b + "/trips/" + a.trip() + "/expenses"),
                post(b + "/trips/" + a.trip() + "/expenses").contentType(MediaType.APPLICATION_JSON)
                        .content(expense(a.tripLine())),
                delete(b + "/trips/" + a.trip() + "/expenses/" + a.tripExpense()));
        for (MockHttpServletRequestBuilder request : requests) {
            mvc.perform(request).andExpect(status().isNotFound());
        }
        // B paying its own payment from A's asset
        String mine = mvc.perform(post(b + "/scheduled-payments").contentType(MediaType.APPLICATION_JSON)
                        .content(PAYMENT))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Integer myPayment = com.jayway.jsonpath.JsonPath.read(mine, "$.id");
        mvc.perform(post(b + "/scheduled-payments/" + myPayment + "/pay").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAssetId\":" + a.asset() + "}"))
                .andExpect(status().isNotFound());
        // filters by an account of A simply find nothing; deleting A's decision by key is a no-op
        mvc.perform(get(b + "/transactions").param("accountId", Long.toString(a.account())))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(delete(b + "/recurring/decisions").param("key", "STREAMING TEST").param("currency", "BRL"))
                .andExpect(status().isNoContent());
        assertSpaceAUntouched();
    }

    @Test
    void listsOfMySpaceNeverShowAnotherSpacesRows() throws Exception {
        String b = "/api/v1/spaces/" + spaceB;
        for (String list : List.of("/accounts", "/assets", "/goals", "/scheduled-payments", "/payment-records",
                "/transactions", "/statements", "/trips", "/budgets")) {
            mvc.perform(get(b + list)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        }
        mvc.perform(get(b + "/category-rules")).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(12))) // B's own copy of the defaults
                .andExpect(jsonPath("$[*].pattern", not(hasItem("SECRET SHOP TEST"))));
        mvc.perform(get(b + "/transactions/review/count")).andExpect(jsonPath("$.pending").value(0));
        mvc.perform(get(b + "/recurring")).andExpect(status().isOk())
                .andExpect(jsonPath("$.charges", hasSize(0)));
        mvc.perform(get(b + "/payment-records/export.csv")).andExpect(status().isOk())
                .andExpect(content().string("period,paid_on,name,type,amount,currency\n"));
        mvc.perform(get(b + "/dashboard/overview")).andExpect(status().isOk())
                .andExpect(jsonPath("$.kpis.netWorth").value(0))
                .andExpect(jsonPath("$.flow", hasSize(0)));
        mvc.perform(get(b + "/dashboard/month").param("month", "2026-12")).andExpect(status().isOk())
                .andExpect(jsonPath("$.expenses").value(0))
                .andExpect(jsonPath("$.futureInstallments").value(0));
        mvc.perform(get(b + "/dashboard/projection")).andExpect(status().isOk())
                .andExpect(jsonPath("$.startBalance").value(0))
                .andExpect(jsonPath("$.events", hasSize(0)));

        mvc.perform(get("/api/v1/spaces")).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(spaceB))
                .andExpect(jsonPath("$[0].personal").value(true))
                .andExpect(jsonPath("$[0].role").value("OWNER"));
    }

    private void assertSpaceAUntouched() throws Exception {
        actAs(USER_A);
        String base = "/api/v1/spaces/" + spaceA;
        mvc.perform(get(base + "/assets")).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Cash (test)"))
                .andExpect(jsonPath("$[0].value").value(4000.00)); // 5000 - the 1000 payment
        mvc.perform(get(base + "/goals")).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get(base + "/scheduled-payments")).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get(base + "/payment-records")).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get(base + "/trips")).andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].spent").value(12.50));
        mvc.perform(get(base + "/accounts")).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get(base + "/transactions").param("reviewed", "false"))
                .andExpect(jsonPath("$[*].id", hasItem((int) a.transaction())));
        mvc.perform(get(base + "/category-rules"))
                .andExpect(jsonPath("$[*].pattern", hasItem("SECRET SHOP TEST")));
        Integer decisions = jdbc.queryForObject("SELECT COUNT(*) FROM recurring_decision WHERE space_id = ?",
                Integer.class, spaceA);
        assertThat(decisions).isEqualTo(1);
        actAs(USER_B);
    }

    /** Every data endpoint (and the space's own routes) under {@code base}, with ids taken from {@code d}. */
    static List<MockHttpServletRequestBuilder> everyEndpoint(String base, SpaceData d) {
        List<MockHttpServletRequestBuilder> r = new ArrayList<>();
        r.add(get(base));
        r.add(patch(base).contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"hijacked\"}"));
        r.add(delete(base));
        r.add(get(base + "/accounts"));
        r.add(post(base + "/accounts").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"x","type":"CREDIT_CARD","institution":"NUBANK","currency":"BRL"}"""));
        r.add(get(base + "/assets"));
        r.add(post(base + "/assets").contentType(MediaType.APPLICATION_JSON).content(ASSET));
        r.add(put(base + "/assets/" + d.asset()).contentType(MediaType.APPLICATION_JSON).content(ASSET));
        r.add(delete(base + "/assets/" + d.asset()));
        r.add(get(base + "/budgets"));
        r.add(put(base + "/budgets/GROCERIES").contentType(MediaType.APPLICATION_JSON)
                .content("{\"monthlyLimit\":1.00}"));
        r.add(get(base + "/category-rules"));
        r.add(post(base + "/category-rules").contentType(MediaType.APPLICATION_JSON)
                .content("{\"pattern\":\"X\",\"category\":\"HEALTH\",\"priority\":1}"));
        r.add(get(base + "/dashboard/month"));
        r.add(get(base + "/dashboard/trend"));
        r.add(get(base + "/dashboard/overview"));
        r.add(get(base + "/dashboard/projection"));
        r.add(get(base + "/goals"));
        r.add(post(base + "/goals").contentType(MediaType.APPLICATION_JSON).content(GOAL));
        r.add(put(base + "/goals/" + d.goal()).contentType(MediaType.APPLICATION_JSON).content(GOAL));
        r.add(delete(base + "/goals/" + d.goal()));
        r.add(post(base + "/goals/" + d.goal() + "/contributions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":10.00}"));
        r.add(get(base + "/scheduled-payments"));
        r.add(post(base + "/scheduled-payments").contentType(MediaType.APPLICATION_JSON).content(PAYMENT));
        r.add(put(base + "/scheduled-payments/" + d.scheduledPayment()).contentType(MediaType.APPLICATION_JSON)
                .content(PAYMENT));
        r.add(delete(base + "/scheduled-payments/" + d.scheduledPayment()));
        r.add(post(base + "/scheduled-payments/" + d.scheduledPayment() + "/pay"));
        r.add(get(base + "/payment-records"));
        r.add(delete(base + "/payment-records/" + d.paymentRecord()));
        r.add(get(base + "/payment-records/export.csv"));
        r.add(get(base + "/recurring"));
        r.add(put(base + "/recurring/decisions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\":\"STREAMING TEST\",\"currency\":\"BRL\",\"decision\":\"CANCEL\"}"));
        r.add(delete(base + "/recurring/decisions").param("key", "STREAMING TEST").param("currency", "BRL"));
        r.add(get(base + "/statements"));
        r.add(multipart(base + "/statements/import").file(pdf()).param("institution", "SANTANDER")
                .param("accountId", Long.toString(d.account())));
        r.add(get(base + "/transactions"));
        r.add(get(base + "/transactions/review/count"));
        r.add(post(base + "/transactions/review").contentType(MediaType.APPLICATION_JSON)
                .content("{\"ids\":[" + d.transaction() + "]}"));
        r.add(patch(base + "/transactions/" + d.transaction()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"category\":\"HEALTH\",\"createRule\":true}"));
        r.add(get(base + "/trips"));
        r.add(post(base + "/trips").contentType(MediaType.APPLICATION_JSON).content(TRIP));
        r.add(put(base + "/trips/" + d.trip()).contentType(MediaType.APPLICATION_JSON).content(TRIP));
        r.add(delete(base + "/trips/" + d.trip()));
        r.add(get(base + "/trips/" + d.trip() + "/expenses"));
        r.add(post(base + "/trips/" + d.trip() + "/expenses").contentType(MediaType.APPLICATION_JSON)
                .content(expense(d.tripLine())));
        r.add(delete(base + "/trips/" + d.trip() + "/expenses/" + d.tripExpense()));
        return r;
    }

    private static final String ASSET = """
            {"name":"x","type":"CASH","currency":"BRL","value":1.00,"liquidity":"HIGH"}""";
    private static final String GOAL = """
            {"name":"x","kind":"SAVINGS","currency":"BRL","targetAmount":10.00}""";
    private static final String PAYMENT = """
            {"name":"x","dayOfMonth":1,"amount":1.00,"currency":"BRL","type":"RENT"}""";
    private static final String TRIP = """
            {"name":"x","startDate":"2026-12-01","endDate":"2026-12-02","currency":"USD",
             "lines":[{"name":"x","limit":1.00}]}""";

    private static String expense(long line) {
        return "{\"lineId\":" + line + ",\"date\":\"2026-12-01\",\"description\":\"x\",\"amount\":1.00}";
    }

    private static MockMultipartFile pdf() {
        return new MockMultipartFile("file", "statement.pdf", MediaType.APPLICATION_PDF_VALUE, new byte[] {1, 2, 3});
    }

    private void actAs(long userId) {
        when(currentUser.id()).thenReturn(userId);
    }
}
