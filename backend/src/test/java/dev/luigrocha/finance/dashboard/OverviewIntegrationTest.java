package dev.luigrocha.finance.dashboard;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountOwner;
import dev.luigrocha.finance.account.AccountRepository;
import dev.luigrocha.finance.account.AccountType;
import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.support.Fixtures;
import dev.luigrocha.finance.support.TestPdfs;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Assets CRUD (Flyway V3 table on H2) and the "normal month" overview fed by a real imported statement. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OverviewIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Test
    void assetsCrudAndOverviewWithNetWorth() throws Exception {
        Account santander = accounts.save(new Account(1L, 1L, "Santander Unique", AccountType.CREDIT_CARD,
                Institution.SANTANDER, CurrencyCode.BRL, AccountOwner.SELF));
        mvc.perform(multipart("/api/v1/spaces/1/statements/import")
                        .file(new MockMultipartFile("file", "statement.pdf", MediaType.APPLICATION_PDF_VALUE,
                                TestPdfs.fromText(Fixtures.text("santander-2026-12.txt"))))
                        .param("institution", "SANTANDER")
                        .param("accountId", santander.getId().toString()))
                .andExpect(status().isCreated());

        String created = mvc.perform(post("/api/v1/spaces/1/assets").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Emergency fund (demo)","type":"CASH","currency":"BRL","value":10000.00,
                         "liquidity":"HIGH"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andReturn().getResponse().getContentAsString();
        Integer fundId = JsonPath.read(created, "$.id");
        mvc.perform(post("/api/v1/spaces/1/assets").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Index fund (demo)","type":"INVESTMENT","currency":"USD","value":100.00,
                         "liquidity":"MEDIUM"}"""))
                .andExpect(status().isCreated());
        String debt = mvc.perform(post("/api/v1/spaces/1/assets").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Card debt (demo)","type":"DEBT","currency":"BRL","value":-2000.00,
                         "liquidity":"DEBT"}"""))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer debtId = JsonPath.read(debt, "$.id");

        mvc.perform(put("/api/v1/spaces/1/assets/" + fundId).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Emergency fund (demo)","type":"CASH","currency":"BRL","value":12000.00,
                         "liquidity":"HIGH"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value(12000.00));
        mvc.perform(get("/api/v1/spaces/1/assets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[2].value").value(-2000.00));
        mvc.perform(delete("/api/v1/spaces/1/assets/999999")).andExpect(status().isNotFound());

        mvc.perform(get("/api/v1/spaces/1/dashboard/overview").param("months", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period.from").value("2026-12"))
                .andExpect(jsonPath("$.period.to").value("2026-12"))
                .andExpect(jsonPath("$.flow", hasSize(1)))
                .andExpect(jsonPath("$.flow[0].kind").value("CARD"))
                .andExpect(jsonPath("$.flow[0].concept").value("Santander Unique (avg 1 statement)"))
                .andExpect(jsonPath("$.flow[0].amountBase").value(-2464.20))
                .andExpect(jsonPath("$.normalMonth.income").value(0))
                .andExpect(jsonPath("$.normalMonth.expenses").value(2464.20))
                .andExpect(jsonPath("$.normalMonth.savingsRate").value(0))
                .andExpect(jsonPath("$.kpis.netWorth").value(10505.00))    // 12000 + 100 * 5.05 - 2000
                .andExpect(jsonPath("$.kpis.liquidAssets").value(12000.00))
                .andExpect(jsonPath("$.kpis.reserveMonths").value(4.87))   // 12000 / 2464.20
                .andExpect(jsonPath("$.kpis.futureInstallments").value(2739.00));

        mvc.perform(delete("/api/v1/spaces/1/assets/" + debtId)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/spaces/1/dashboard/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period.from").value("2026-09"))
                .andExpect(jsonPath("$.flow[0].amountBase").value(-2464.20))   // 1 statement -> divided by 1
                .andExpect(jsonPath("$.kpis.netWorth").value(12505.00));
        mvc.perform(get("/api/v1/spaces/1/dashboard/overview").param("months", "0"))
                .andExpect(status().isBadRequest());
    }
}
