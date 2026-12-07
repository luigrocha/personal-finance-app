package dev.luigrocha.finance.transaction;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.config.SecurityConfig;
import dev.luigrocha.finance.support.AnySpaceMember;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(TransactionController.class)
@Import({SecurityConfig.class, AnySpaceMember.class})
@ActiveProfiles("test")
class TransactionControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TransactionService service;

    private static final TransactionDto AMAZON = new TransactionDto(100L, 1L, 10L, LocalDate.of(2026, 11, 12),
            "AMAZON MARKETPLACE", new BigDecimal("129.90"), CurrencyCode.BRL, Category.ONLINE_SHOPPING,
            new TransactionDto.Installment(2, 6), TransactionKind.INSTALLMENT, false);

    @Test
    void searchReturnsContractShape() throws Exception {
        when(service.search(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), 1L, Category.ONLINE_SHOPPING, null))
                .thenReturn(List.of(AMAZON));

        mvc.perform(get("/api/v1/spaces/1/transactions")
                        .param("from", "2026-11-01").param("to", "2026-11-30")
                        .param("accountId", "1").param("category", "ONLINE_SHOPPING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(100))
                .andExpect(jsonPath("$[0].statementId").value(10))
                .andExpect(jsonPath("$[0].date").value("2026-11-12"))
                .andExpect(jsonPath("$[0].amount").value(129.90))
                .andExpect(jsonPath("$[0].currency").value("BRL"))
                .andExpect(jsonPath("$[0].installment.number").value(2))
                .andExpect(jsonPath("$[0].installment.total").value(6))
                .andExpect(jsonPath("$[0].kind").value("INSTALLMENT"));
    }

    @Test
    void invalidCategoryIsA400Problem() throws Exception {
        mvc.perform(get("/api/v1/spaces/1/transactions").param("category", "NOPE"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Invalid request"));
    }

    @Test
    void patchRecategorizes() throws Exception {
        TransactionDto updated = new TransactionDto(100L, 1L, 10L, AMAZON.date(), AMAZON.description(),
                AMAZON.amount(), AMAZON.currency(), Category.GROCERIES, AMAZON.installment(), AMAZON.kind(), true);
        when(service.recategorize(eq(100L), any())).thenReturn(updated);

        mvc.perform(patch("/api/v1/spaces/1/transactions/100")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"GROCERIES\",\"createRule\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.category").value("GROCERIES"));
        verify(service).recategorize(100L, new UpdateTransactionRequest(Category.GROCERIES, true));
    }

    @Test
    void patchWithoutCategoryIsRejected() throws Exception {
        mvc.perform(patch("/api/v1/spaces/1/transactions/100").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    void unknownTransactionIs404Problem() throws Exception {
        when(service.recategorize(eq(999L), any())).thenThrow(new NotFoundException("Transaction", 999L));

        mvc.perform(patch("/api/v1/spaces/1/transactions/999")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"category\":\"GROCERIES\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.detail").value("Transaction 999 not found"));
    }

    @Test
    void listsTheReviewInbox() throws Exception {
        when(service.search(null, null, null, null, false)).thenReturn(List.of(AMAZON));

        mvc.perform(get("/api/v1/spaces/1/transactions").param("reviewed", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reviewed").value(false));
    }

    @Test
    void countsPendingReview() throws Exception {
        when(service.pendingReview()).thenReturn(new ReviewCount(7));

        mvc.perform(get("/api/v1/spaces/1/transactions/review/count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pending").value(7));
    }

    @Test
    void reviewsInBulk() throws Exception {
        when(service.review(any())).thenReturn(List.of(AMAZON));

        mvc.perform(post("/api/v1/spaces/1/transactions/review").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"ids\":[100,101],\"category\":\"GROCERIES\",\"createRule\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(100));
    }

    @Test
    void reviewWithoutIdsIs400() throws Exception {
        mvc.perform(post("/api/v1/spaces/1/transactions/review").contentType(MediaType.APPLICATION_JSON).content("{\"ids\":[]}"))
                .andExpect(status().isBadRequest());
    }
}
