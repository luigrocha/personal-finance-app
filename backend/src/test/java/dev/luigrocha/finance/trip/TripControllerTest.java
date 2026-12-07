package dev.luigrocha.finance.trip;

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

@WebMvcTest(TripController.class)
@Import({SecurityConfig.class, AnySpaceMember.class})
@ActiveProfiles("test")
class TripControllerTest {

    private static final TripDto TRIP = new TripDto(9L, "Demo trip", LocalDate.of(2026, 12, 16),
            LocalDate.of(2027, 1, 14), CurrencyCode.USD, "ONGOING", 6, 30, new BigDecimal("0.2000"),
            new BigDecimal("1200.00"), new BigDecimal("240.00"), new BigDecimal("960.00"), new BigDecimal("6000.00"),
            new BigDecimal("1200.00"), List.of(new TripDto.LineDto(2L, "Gifts", new BigDecimal("200.00"),
                    new BigDecimal("90.00"), new BigDecimal("110.00"), new BigDecimal("0.4500"), true)));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private TripService service;

    @Test
    void listMatchesContract() throws Exception {
        when(service.list()).thenReturn(List.of(TRIP));

        mvc.perform(get("/api/v1/spaces/1/trips"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("ONGOING"))
                .andExpect(jsonPath("$[0].day").value(6))
                .andExpect(jsonPath("$[0].expectedShare").value(0.2))
                .andExpect(jsonPath("$[0].lines[0].overPace").value(true));
    }

    @Test
    void createReturns201() throws Exception {
        when(service.create(any())).thenReturn(TRIP);

        mvc.perform(post("/api/v1/spaces/1/trips").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Demo trip","startDate":"2026-12-16","endDate":"2027-01-14","currency":"USD",
                         "lines":[{"name":"Gifts","limit":200}]}"""))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/spaces/1/trips/9"));
    }

    @Test
    void endBeforeStartIs400() throws Exception {
        mvc.perform(post("/api/v1/spaces/1/trips").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"X","startDate":"2027-01-14","endDate":"2026-12-16","currency":"USD",
                         "lines":[{"name":"Gifts","limit":200}]}"""))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void addsAnExpense() throws Exception {
        when(service.addExpense(eq(9L), any())).thenReturn(TRIP);

        mvc.perform(post("/api/v1/spaces/1/trips/9/expenses").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lineId\":2,\"date\":\"2026-12-20\",\"description\":\"Gifts\",\"amount\":90}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.spent").value(240.00));
    }
}
