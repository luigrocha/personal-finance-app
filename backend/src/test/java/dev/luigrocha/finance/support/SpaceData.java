package dev.luigrocha.finance.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.time.LocalDate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * One row of every kind in a space, created through the API as the current (mocked) user: account, imported
 * statement with its transactions, asset, goal, scheduled payment marked as paid, budget, rule, recurring decision
 * and a trip with an expense. All values are invented.
 */
public record SpaceData(Long spaceId, long account, long statement, long transaction, long asset, long goal,
                        long scheduledPayment, long paymentRecord, long rule, long trip, long tripLine,
                        long tripExpense) {

    public static SpaceData populate(MockMvc mvc, Long spaceId) throws Exception {
        String base = "/api/v1/spaces/" + spaceId;
        long account = id(mvc, post(base + "/accounts"), """
                {"name":"Card (test)","type":"CREDIT_CARD","institution":"SANTANDER","currency":"BRL"}""");
        String summary = mvc.perform(multipart(base + "/statements/import")
                        .file(new MockMultipartFile("file", "statement.pdf", MediaType.APPLICATION_PDF_VALUE,
                                TestPdfs.fromText(Fixtures.text("santander-2026-12.txt"))))
                        .param("institution", "SANTANDER")
                        .param("accountId", Long.toString(account)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long statement = ((Number) JsonPath.read(summary, "$.id")).longValue();
        String txs = mvc.perform(get(base + "/transactions")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long transaction = ((Number) JsonPath.read(txs, "$[0].id")).longValue();
        long asset = id(mvc, post(base + "/assets"), """
                {"name":"Cash (test)","type":"CASH","currency":"BRL","value":5000.00,"liquidity":"HIGH"}""");
        long goal = id(mvc, post(base + "/goals"), """
                {"name":"Goal (test)","kind":"SAVINGS","currency":"BRL","targetAmount":1000.00}""");
        long scheduledPayment = id(mvc, post(base + "/scheduled-payments"), """
                {"name":"Rent (test)","dayOfMonth":5,"amount":1000.00,"currency":"BRL","type":"RENT"}""");
        long paymentRecord = id(mvc, post(base + "/scheduled-payments/" + scheduledPayment + "/pay"),
                "{\"fromAssetId\":" + asset + "}");
        mvc.perform(put(base + "/budgets/GROCERIES").contentType(MediaType.APPLICATION_JSON)
                .content("{\"monthlyLimit\":321.00}")).andExpect(status().isOk());
        long rule = id(mvc, post(base + "/category-rules"), """
                {"pattern":"SECRET SHOP TEST","category":"HEALTH","priority":300}""");
        mvc.perform(put(base + "/recurring/decisions").contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\":\"STREAMING TEST\",\"currency\":\"BRL\",\"decision\":\"KEEP\"}"))
                .andExpect(status().isOk());
        LocalDate start = LocalDate.of(2026, 12, 1);
        String trip = mvc.perform(post(base + "/trips").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Trip (test)","startDate":"%s","endDate":"%s","currency":"USD",
                         "lines":[{"name":"Food","limit":100.00}]}""".formatted(start, start.plusDays(5))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long tripId = ((Number) JsonPath.read(trip, "$.id")).longValue();
        long line = ((Number) JsonPath.read(trip, "$.lines[0].id")).longValue();
        mvc.perform(post(base + "/trips/" + tripId + "/expenses").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineId\":" + line + ",\"date\":\"" + start + "\",\"description\":\"Lunch\","
                                + "\"amount\":12.50}"))
                .andExpect(status().isOk());
        String expenses = mvc.perform(get(base + "/trips/" + tripId + "/expenses")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        long expense = ((Number) JsonPath.read(expenses, "$[0].id")).longValue();
        return new SpaceData(spaceId, account, statement, transaction, asset, goal, scheduledPayment, paymentRecord,
                rule, tripId, line, expense);
    }

    private static long id(MockMvc mvc, MockHttpServletRequestBuilder request, String body) throws Exception {
        String json = mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.id")).longValue();
    }
}
