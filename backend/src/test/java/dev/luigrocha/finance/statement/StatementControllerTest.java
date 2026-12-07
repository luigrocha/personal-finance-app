package dev.luigrocha.finance.statement;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.config.SecurityConfig;
import dev.luigrocha.finance.support.AnySpaceMember;
import dev.luigrocha.finance.common.error.UnsupportedStatementLayoutException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(StatementController.class)
@Import({SecurityConfig.class, AnySpaceMember.class})
@ActiveProfiles("test")
class StatementControllerTest {

    private static final MockMultipartFile PDF =
            new MockMultipartFile("file", "fatura.pdf", MediaType.APPLICATION_PDF_VALUE, new byte[] {1, 2, 3});

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private StatementImportService importService;

    @MockitoBean
    private StatementService statementService;

    private static final StatementSummary SUMMARY = new StatementSummary(10L, 1L, Institution.SANTANDER,
            LocalDate.of(2026, 12, 7), LocalDate.of(2026, 11, 30), new BigDecimal("3456.78"), CurrencyCode.BRL,
            42, true, List.of());

    @Test
    void importReturns201WithSummary() throws Exception {
        when(importService.importPdf(any(), eq(Institution.SANTANDER), eq(1L))).thenReturn(SUMMARY);

        mvc.perform(multipart("/api/v1/spaces/1/statements/import").file(PDF)
                        .param("institution", "SANTANDER").param("accountId", "1"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/spaces/1/statements/10"))
                .andExpect(jsonPath("$.dueDate").value("2026-12-07"))
                .andExpect(jsonPath("$.closingDate").value("2026-11-30"))
                .andExpect(jsonPath("$.total").value(3456.78))
                .andExpect(jsonPath("$.transactionCount").value(42))
                .andExpect(jsonPath("$.reconciled").value(true))
                .andExpect(jsonPath("$.warnings").isArray());
    }

    @Test
    void unknownLayoutIs422Problem() throws Exception {
        when(importService.importPdf(any(), any(), any()))
                .thenThrow(new UnsupportedStatementLayoutException("Could not find 'Total a Pagar'"));

        mvc.perform(multipart("/api/v1/spaces/1/statements/import").file(PDF)
                        .param("institution", "SANTANDER").param("accountId", "1"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Unsupported statement layout"))
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.type").exists());
    }

    @Test
    void missingFileIs400() throws Exception {
        mvc.perform(multipart("/api/v1/spaces/1/statements/import").param("institution", "NUBANK").param("accountId", "1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void listFiltersByAccount() throws Exception {
        when(statementService.list(1L)).thenReturn(List.of(SUMMARY));

        mvc.perform(get("/api/v1/spaces/1/statements").param("accountId", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(10))
                .andExpect(jsonPath("$[0].institution").value("SANTANDER"));
    }
}
