package dev.luigrocha.finance.budget;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.config.SecurityConfig;
import dev.luigrocha.finance.support.AnySpaceMember;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(BudgetController.class)
@Import({SecurityConfig.class, AnySpaceMember.class})
@ActiveProfiles("test")
class BudgetControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private BudgetService service;

    @Test
    void listsBudgets() throws Exception {
        when(service.list()).thenReturn(List.of(
                new BudgetDto(1L, Category.ONLINE_SHOPPING, new BigDecimal("300.00"), CurrencyCode.BRL)));

        mvc.perform(get("/api/v1/spaces/1/budgets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].category").value("ONLINE_SHOPPING"))
                .andExpect(jsonPath("$[0].monthlyLimit").value(300.00))
                .andExpect(jsonPath("$[0].currency").value("BRL"));
    }

    @Test
    void putUpdatesLimit() throws Exception {
        when(service.upsert(Category.GROCERIES, new UpdateBudgetRequest(new BigDecimal("850.50"))))
                .thenReturn(new BudgetDto(3L, Category.GROCERIES, new BigDecimal("850.50"), CurrencyCode.BRL));

        mvc.perform(put("/api/v1/spaces/1/budgets/GROCERIES")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"monthlyLimit\": 850.50}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthlyLimit").value(850.50));
    }

    @Test
    void negativeLimitIsRejected() throws Exception {
        mvc.perform(put("/api/v1/spaces/1/budgets/GROCERIES")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"monthlyLimit\": -1}"))
                .andExpect(status().isBadRequest());
    }
}
