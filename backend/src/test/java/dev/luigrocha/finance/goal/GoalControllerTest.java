package dev.luigrocha.finance.goal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.common.config.SecurityConfig;
import dev.luigrocha.finance.support.AnySpaceMember;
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

@WebMvcTest(GoalController.class)
@Import({SecurityConfig.class, AnySpaceMember.class})
@ActiveProfiles("test")
class GoalControllerTest {

    private static final GoalDto TRIP = new GoalDto(1L, "Trip", GoalKind.SAVINGS, CurrencyCode.USD,
            new BigDecimal("1500.00"), new BigDecimal("450.00"), new BigDecimal("1050.00"), new BigDecimal("0.3000"),
            null, LocalDate.of(2027, 4, 1), 4, new BigDecimal("262.50"), null, null, "MANUAL", null);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private GoalService service;

    @Test
    void listMatchesContract() throws Exception {
        when(service.list()).thenReturn(List.of(TRIP));

        mvc.perform(get("/api/v1/spaces/1/goals"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].kind").value("SAVINGS"))
                .andExpect(jsonPath("$[0].target").value(1500.00))
                .andExpect(jsonPath("$[0].progress").value(0.3))
                .andExpect(jsonPath("$[0].targetDate").value("2027-04-01"))
                .andExpect(jsonPath("$[0].monthsLeft").value(4))
                .andExpect(jsonPath("$[0].monthlyNeeded").value(262.50))
                .andExpect(jsonPath("$[0].savedSource").value("MANUAL"));
    }

    @Test
    void createReturns201WithLocation() throws Exception {
        when(service.create(any())).thenReturn(TRIP);

        mvc.perform(post("/api/v1/spaces/1/goals").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Trip","kind":"SAVINGS","currency":"USD","targetAmount":1500,
                         "targetDate":"2027-04-01","savedAmount":450}"""))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/spaces/1/goals/1"));
    }

    @Test
    void savingsWithoutTargetAmountIs400() throws Exception {
        mvc.perform(post("/api/v1/spaces/1/goals").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Trip","kind":"SAVINGS","currency":"USD"}"""))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void emergencyWithoutMonthsIs400() throws Exception {
        mvc.perform(post("/api/v1/spaces/1/goals").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Fund","kind":"EMERGENCY","currency":"BRL"}"""))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void contributionDelegates() throws Exception {
        when(service.contribute(eq(1L), any())).thenReturn(TRIP);

        mvc.perform(post("/api/v1/spaces/1/goals/1/contributions").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").value(450.00));
    }
}
