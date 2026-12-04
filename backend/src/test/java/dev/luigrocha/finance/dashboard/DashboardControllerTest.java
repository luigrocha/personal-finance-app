package dev.luigrocha.finance.dashboard;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.config.SecurityConfig;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.dashboard.MonthSummary.BudgetStatus;
import dev.luigrocha.finance.dashboard.MonthSummary.CategoryAmount;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(DashboardController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class DashboardControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private DashboardService service;

    @Test
    void monthSummaryMatchesContract() throws Exception {
        when(service.monthSummary(YearMonth.of(2026, 12), Basis.BILLING)).thenReturn(new MonthSummary("2026-12", CurrencyCode.BRL,
                new BigDecimal("5.05"), new BigDecimal("10500.00"), new BigDecimal("11250.40"),
                new BigDecimal("-750.40"), new BigDecimal("-0.071"),
                List.of(new BudgetStatus(Category.ONLINE_SHOPPING, new BigDecimal("1250.00"), new BigDecimal("300.00"),
                        new BigDecimal("6.86"), new BigDecimal("0.13"))),
                List.of(new CategoryAmount(Category.GROCERIES, new BigDecimal("980.25"))),
                new BigDecimal("4200.00")));

        mvc.perform(get("/api/v1/dashboard/month").param("month", "2026-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2026-12"))
                .andExpect(jsonPath("$.fxUsd").value(5.05))
                .andExpect(jsonPath("$.savingsRate").value(-0.071))
                .andExpect(jsonPath("$.budgets[0].limit").value(300.00))
                .andExpect(jsonPath("$.budgets[0].pctUsed").value(6.86))
                .andExpect(jsonPath("$.budgets[0].expectedPct").value(0.13))
                .andExpect(jsonPath("$.byCategory[0].amount").value(980.25))
                .andExpect(jsonPath("$.futureInstallments").value(4200.00));
    }

    @Test
    void invalidMonthIs400() throws Exception {
        mvc.perform(get("/api/v1/dashboard/month").param("month", "december"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void trendDefaultsToTwelveMonths() throws Exception {
        when(service.trend(12, Basis.BILLING)).thenReturn(List.of(new TrendPoint("2026-01", new BigDecimal("5100.00"),
                new BigDecimal("1800.00"), new BigDecimal("700.00"), new BigDecimal("2600.00"))));

        mvc.perform(get("/api/v1/dashboard/trend"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].month").value("2026-01"))
                .andExpect(jsonPath("$[0].installmentsPrevious").value(1800.00))
                .andExpect(jsonPath("$[0].installmentsNew").value(700.00))
                .andExpect(jsonPath("$[0].upfront").value(2600.00));
    }
}
