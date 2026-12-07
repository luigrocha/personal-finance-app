package dev.luigrocha.finance.dashboard;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.config.SecurityConfig;
import dev.luigrocha.finance.support.AnySpaceMember;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.dashboard.MonthSummary.BudgetStatus;
import dev.luigrocha.finance.dashboard.MonthSummary.CategoryAmount;
import dev.luigrocha.finance.dashboard.Overview.CutBack;
import dev.luigrocha.finance.dashboard.Overview.CutBackItem;
import dev.luigrocha.finance.dashboard.Overview.FlowKind;
import dev.luigrocha.finance.dashboard.Overview.FlowLine;
import dev.luigrocha.finance.dashboard.Overview.Kpis;
import dev.luigrocha.finance.dashboard.Overview.NormalMonth;
import dev.luigrocha.finance.dashboard.Overview.Period;
import java.math.BigDecimal;
import java.time.LocalDate;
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
@Import({SecurityConfig.class, AnySpaceMember.class})
@ActiveProfiles("test")
class DashboardControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private DashboardService service;

    @MockitoBean
    private OverviewService overviewService;

    @MockitoBean
    private ProjectionService projectionService;

    @Test
    void monthSummaryMatchesContract() throws Exception {
        when(service.monthSummary(YearMonth.of(2026, 12), Basis.BILLING)).thenReturn(new MonthSummary("2026-12", CurrencyCode.BRL,
                new BigDecimal("5.05"), new BigDecimal("10500.00"), new BigDecimal("11250.40"),
                new BigDecimal("-750.40"), new BigDecimal("-0.071"),
                List.of(new BudgetStatus(Category.ONLINE_SHOPPING, new BigDecimal("1250.00"), new BigDecimal("300.00"),
                        new BigDecimal("6.86"), new BigDecimal("0.13"))),
                List.of(new CategoryAmount(Category.GROCERIES, new BigDecimal("980.25"))),
                new BigDecimal("4200.00")));

        mvc.perform(get("/api/v1/spaces/1/dashboard/month").param("month", "2026-12"))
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
        mvc.perform(get("/api/v1/spaces/1/dashboard/month").param("month", "december"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void trendDefaultsToTwelveMonths() throws Exception {
        when(service.trend(12, Basis.BILLING)).thenReturn(List.of(new TrendPoint("2026-01", new BigDecimal("5100.00"),
                new BigDecimal("1800.00"), new BigDecimal("700.00"), new BigDecimal("2600.00"))));

        mvc.perform(get("/api/v1/spaces/1/dashboard/trend"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].month").value("2026-01"))
                .andExpect(jsonPath("$[0].installmentsPrevious").value(1800.00))
                .andExpect(jsonPath("$[0].installmentsNew").value(700.00))
                .andExpect(jsonPath("$[0].upfront").value(2600.00));
    }

    @Test
    void overviewDefaultsToFourMonthsAndMatchesContract() throws Exception {
        when(overviewService.overview(4)).thenReturn(new Overview(new Period("2026-09", "2026-12", 4),
                CurrencyCode.BRL, new BigDecimal("5.05"),
                new NormalMonth(new BigDecimal("10500.00"), new BigDecimal("3000.00"), new BigDecimal("8200.00"),
                        new BigDecimal("11200.00"), new BigDecimal("-700.00"), new BigDecimal("-0.067")),
                List.of(new FlowLine("Salary", FlowKind.INCOME, CurrencyCode.BRL, new BigDecimal("7500.00"),
                                new BigDecimal("7500.00")),
                        new FlowLine("Santander Unique (avg 4 statements)", FlowKind.CARD, CurrencyCode.BRL,
                                new BigDecimal("-6000.00"), new BigDecimal("-6000.00"))),
                new CutBack(List.of(new CutBackItem(Category.ONLINE_SHOPPING, new BigDecimal("1500.00"),
                        new BigDecimal("300.00"), new BigDecimal("1200.00"))), new BigDecimal("2500.00"),
                        new BigDecimal("1800.00")),
                new Kpis(new BigDecimal("1500.00"), new BigDecimal("9000.00"), new BigDecimal("120000.00"),
                        new BigDecimal("15000.00"), new BigDecimal("1.34"))));

        mvc.perform(get("/api/v1/spaces/1/dashboard/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.period.from").value("2026-09"))
                .andExpect(jsonPath("$.period.to").value("2026-12"))
                .andExpect(jsonPath("$.period.months").value(4))
                .andExpect(jsonPath("$.currency").value("BRL"))
                .andExpect(jsonPath("$.fxUsd").value(5.05))
                .andExpect(jsonPath("$.normalMonth.cardSpending").value(8200.00))
                .andExpect(jsonPath("$.normalMonth.savingsRate").value(-0.067))
                .andExpect(jsonPath("$.flow[0].kind").value("INCOME"))
                .andExpect(jsonPath("$.flow[1].concept").value("Santander Unique (avg 4 statements)"))
                .andExpect(jsonPath("$.flow[1].amountOriginal").value(-6000.00))
                .andExpect(jsonPath("$.flow[1].amountBase").value(-6000.00))
                .andExpect(jsonPath("$.cutBack.items[0].category").value("ONLINE_SHOPPING"))
                .andExpect(jsonPath("$.cutBack.items[0].savings").value(1200.00))
                .andExpect(jsonPath("$.cutBack.balanceWithCaps").value(1800.00))
                .andExpect(jsonPath("$.kpis.netWorth").value(120000.00))
                .andExpect(jsonPath("$.kpis.reserveMonths").value(1.34));
    }

    @Test
    void overviewOutOfRangeMonthsIs400() throws Exception {
        when(overviewService.overview(25)).thenThrow(new BadRequestException("'months' must be between 1 and 24"));

        mvc.perform(get("/api/v1/spaces/1/dashboard/overview").param("months", "25"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("'months' must be between 1 and 24"));
        mvc.perform(get("/api/v1/spaces/1/dashboard/overview").param("months", "abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void projectionMatchesContract() throws Exception {
        LocalDate d = LocalDate.of(2026, 12, 6);
        Projection.Point p = new Projection.Point(d, new BigDecimal("900.00"));
        when(projectionService.project(90)).thenReturn(new Projection(d, 90, CurrencyCode.BRL, new BigDecimal("5.05"),
                new BigDecimal("1000.00"), new BigDecimal("4300.00"), p, null, java.util.List.of(p),
                java.util.List.of(new Projection.Event(d, 2L, "Phone", dev.luigrocha.finance.schedule.PaymentType.UTILITY,
                        CurrencyCode.BRL, new BigDecimal("100.00"), new BigDecimal("-100.00"), true)), true));

        mvc.perform(get("/api/v1/spaces/1/dashboard/projection"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.start").value("2026-12-06"))
                .andExpect(jsonPath("$.startBalance").value(1000.00))
                .andExpect(jsonPath("$.lowest.balance").value(900.00))
                .andExpect(jsonPath("$.firstNegative").doesNotExist())
                .andExpect(jsonPath("$.points[0].date").value("2026-12-06"))
                .andExpect(jsonPath("$.events[0].amountBase").value(-100.00))
                .andExpect(jsonPath("$.events[0].overdue").value(true));
    }
}
