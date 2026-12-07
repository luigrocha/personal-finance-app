package dev.luigrocha.finance.statement;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountOwner;
import dev.luigrocha.finance.account.AccountRepository;
import dev.luigrocha.finance.account.AccountType;
import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.support.Fixtures;
import dev.luigrocha.finance.support.TestPdfs;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * End-to-end import: a synthetic statement is rendered into a real PDF in memory, uploaded through the
 * REST API, extracted with PDFBox, parsed, categorized with the Flyway-seeded rules and persisted (H2).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class StatementImportIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    private Account santander;

    @BeforeEach
    void createAccount() {
        santander = accounts.save(new Account(1L, 1L, "Santander Unique", AccountType.CREDIT_CARD,
                Institution.SANTANDER, CurrencyCode.BRL, AccountOwner.SELF));
    }

    @Test
    void importsPdfCategorizesAndFeedsTheDashboard() throws Exception {
        upload(TestPdfs.fromText(Fixtures.text("santander-2026-12.txt")), Institution.SANTANDER)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.institution").value("SANTANDER"))
                .andExpect(jsonPath("$.dueDate").value("2026-12-07"))
                .andExpect(jsonPath("$.total").value(2464.20))
                .andExpect(jsonPath("$.transactionCount").value(14))
                .andExpect(jsonPath("$.reconciled").value(true))
                .andExpect(jsonPath("$.warnings", hasSize(0)));

        mvc.perform(get("/api/v1/spaces/1/transactions").param("accountId", santander.getId().toString())
                        .param("category", "ONLINE_SHOPPING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].description").value("AMAZON MARKETPLACE"))
                .andExpect(jsonPath("$[0].kind").value("INSTALLMENT"))
                .andExpect(jsonPath("$[0].installment.number").value(6));

        mvc.perform(get("/api/v1/spaces/1/transactions").param("category", "FEES_INTEREST"))
                .andExpect(jsonPath("$", hasSize(3)));

        // purchase basis: by purchase date (November)
        mvc.perform(get("/api/v1/spaces/1/dashboard/month").param("month", "2026-11").param("basis", "PURCHASE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expenses").value(2464.20));

        // billing basis (default): the same charges land in the statement's due month (December)
        mvc.perform(get("/api/v1/spaces/1/dashboard/month").param("month", "2026-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expenses").value(2464.20))
                .andExpect(jsonPath("$.budgets", hasSize(6)))
                // MAGAZINE 249.90 x 8 + RENNER 189.90 x 2 + ANUIDADE 45.00 x 8
                .andExpect(jsonPath("$.futureInstallments").value(2739.00));

        mvc.perform(get("/api/v1/spaces/1/statements").param("accountId", santander.getId().toString()))
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void reimportingTheSameStatementIsAConflict() throws Exception {
        byte[] pdf = TestPdfs.fromText(Fixtures.text("santander-2026-12.txt"));
        upload(pdf, Institution.SANTANDER).andExpect(status().isCreated());
        upload(pdf, Institution.SANTANDER).andExpect(status().isConflict());
    }

    @Test
    void unknownLayoutIs422() throws Exception {
        upload(TestPdfs.fromText(Fixtures.text("unknown-layout.txt")), Institution.NUBANK)
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.title").value("Unsupported statement layout"));
    }

    @Test
    void institutionWithoutParserIs422() throws Exception {
        upload(TestPdfs.fromText("anything"), Institution.MERCADO_PAGO)
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void nonPdfIs400() throws Exception {
        upload("not a pdf".getBytes(), Institution.SANTANDER).andExpect(status().isBadRequest());
    }

    @Test
    void unknownAccountIs404() throws Exception {
        mvc.perform(multipart("/api/v1/spaces/1/statements/import")
                        .file(new MockMultipartFile("file", "f.pdf", MediaType.APPLICATION_PDF_VALUE, new byte[] {1}))
                        .param("institution", "SANTANDER").param("accountId", "9999"))
                .andExpect(status().isNotFound());
    }

    @Test
    void meReturnsDemoUser() throws Exception {
        mvc.perform(get("/api/v1/me"))
                .andExpect(jsonPath("$.name").value("Demo User"))
                .andExpect(jsonPath("$.baseCurrency").value("BRL"));
    }

    private ResultActions upload(byte[] content, Institution institution) throws Exception {
        return mvc.perform(multipart("/api/v1/spaces/1/statements/import")
                .file(new MockMultipartFile("file", "statement.pdf", MediaType.APPLICATION_PDF_VALUE, content))
                .param("institution", institution.name())
                .param("accountId", santander.getId().toString()));
    }
}
