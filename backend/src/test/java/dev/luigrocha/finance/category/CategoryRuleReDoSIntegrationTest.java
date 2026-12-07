package dev.luigrocha.finance.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountOwner;
import dev.luigrocha.finance.account.AccountRepository;
import dev.luigrocha.finance.account.AccountType;
import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.support.Fixtures;
import dev.luigrocha.finance.support.TestPdfs;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Security review #7: a user rule cannot hang an import, and over-long patterns are refused. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CategoryRuleReDoSIntegrationTest {

    private static final String RULES = "/api/v1/spaces/1/category-rules";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private AccountRepository accounts;

    @Test
    @Timeout(30)
    void theReportedBacktrackingRuleDoesNotSlowDownAnImport() throws Exception {
        mvc.perform(post(RULES).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pattern\":\"(?:.*?){20}!\",\"category\":\"OTHER\",\"priority\":1000}"))
                .andExpect(status().isCreated());
        Account card = accounts.save(new Account(1L, 1L, "Card (test)", AccountType.CREDIT_CARD,
                Institution.SANTANDER, CurrencyCode.BRL, AccountOwner.SELF));

        long start = System.nanoTime();
        mvc.perform(multipart("/api/v1/spaces/1/statements/import")
                        .file(new MockMultipartFile("file", "statement.pdf", MediaType.APPLICATION_PDF_VALUE,
                                TestPdfs.fromText(Fixtures.text("santander-2026-12.txt"))))
                        .param("institution", "SANTANDER").param("accountId", card.getId().toString()))
                .andExpect(status().isCreated());
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(10));
    }

    @Test
    void patternsLongerThan200CharactersOrWithBackReferencesAre400() throws Exception {
        mvc.perform(post(RULES).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pattern\":\"" + "A".repeat(201) + "\",\"category\":\"OTHER\",\"priority\":10}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(RULES).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pattern\":\"(A)\\\\1\",\"category\":\"OTHER\",\"priority\":10}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post(RULES).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pattern\":\"" + "A".repeat(200) + "\",\"category\":\"OTHER\",\"priority\":10}"))
                .andExpect(status().isCreated());
    }
}
