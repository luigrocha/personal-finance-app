package dev.luigrocha.finance.recurring;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.config.SecurityConfig;
import dev.luigrocha.finance.common.money.CurrencyCode;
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

@WebMvcTest(RecurringController.class)
@Import(SecurityConfig.class)
@ActiveProfiles("test")
class RecurringControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RecurringService service;

    @Test
    void reportMatchesContract() throws Exception {
        RecurringCharge netflix = new RecurringCharge("NETFLIX", "NETFLIX COM", Category.SUBSCRIPTIONS, CurrencyCode.BRL,
                6, LocalDate.of(2026, 12, 6), new BigDecimal("44.90"), new BigDecimal("39.90"), new BigDecimal("0.1253"),
                false, new BigDecimal("44.90"), new BigDecimal("538.80"),
                List.of(new RecurringCharge.MonthAmount(YearMonth.of(2026, 12), new BigDecimal("44.90"))));
        when(service.detect(6)).thenReturn(new RecurringReport(YearMonth.of(2026, 7), YearMonth.of(2026, 12),
                CurrencyCode.BRL, new BigDecimal("5.05"), new BigDecimal("44.90"), new BigDecimal("538.80"), 1,
                List.of(netflix)));

        mvc.perform(get("/api/v1/recurring"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.from").value("2026-07"))
                .andExpect(jsonPath("$.monthlyTotal").value(44.90))
                .andExpect(jsonPath("$.priceIncreases").value(1))
                .andExpect(jsonPath("$.charges[0].key").value("NETFLIX"))
                .andExpect(jsonPath("$.charges[0].priceChange").value(0.1253))
                .andExpect(jsonPath("$.charges[0].missing").value(false))
                .andExpect(jsonPath("$.charges[0].history[0].month").value("2026-12"));
    }
}
