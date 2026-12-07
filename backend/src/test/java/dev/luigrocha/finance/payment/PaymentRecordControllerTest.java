package dev.luigrocha.finance.payment;

import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.common.config.SecurityConfig;
import dev.luigrocha.finance.support.AnySpaceMember;
import dev.luigrocha.finance.common.error.ConflictException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(PaymentRecordController.class)
@Import({SecurityConfig.class, AnySpaceMember.class})
@ActiveProfiles("test")
class PaymentRecordControllerTest {

    private static final PaymentRecordDto RENT = new PaymentRecordDto(7L, 3L, "Rent", YearMonth.of(2026, 12),
            LocalDate.of(2026, 12, 6), new BigDecimal("2300.00"), CurrencyCode.BRL, 1L, null);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PaymentRecordService service;

    @Test
    void listParsesTheMonth() throws Exception {
        when(service.list(YearMonth.of(2026, 12))).thenReturn(List.of(RENT));

        mvc.perform(get("/api/v1/spaces/1/payment-records").param("month", "2026-12"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].period").value("2026-12"))
                .andExpect(jsonPath("$[0].paidOn").value("2026-12-06"))
                .andExpect(jsonPath("$[0].fromAssetId").value(1));
        mvc.perform(get("/api/v1/spaces/1/payment-records").param("month", "2026-13"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void payReturns201WithAndWithoutBody() throws Exception {
        when(service.pay(eq(3L), any())).thenReturn(RENT);

        mvc.perform(post("/api/v1/spaces/1/scheduled-payments/3/pay").contentType(MediaType.APPLICATION_JSON).content("""
                        {"paidOn":"2026-12-06","amount":2300.00,"period":"2026-12","fromAssetId":1}"""))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/spaces/1/payment-records/7"))
                .andExpect(jsonPath("$.name").value("Rent"));
        verify(service).pay(3L, new PayRequest(LocalDate.of(2026, 12, 6), new BigDecimal("2300.00"),
                YearMonth.of(2026, 12), 1L, null));

        when(service.pay(eq(4L), isNull())).thenReturn(RENT);
        mvc.perform(post("/api/v1/spaces/1/scheduled-payments/4/pay")).andExpect(status().isCreated());
    }

    @Test
    void payValidatesAndMapsConflicts() throws Exception {
        mvc.perform(post("/api/v1/spaces/1/scheduled-payments/3/pay").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":-1}"))
                .andExpect(status().isBadRequest());

        when(service.pay(eq(3L), any())).thenThrow(new ConflictException("already paid"));
        mvc.perform(post("/api/v1/spaces/1/scheduled-payments/3/pay").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void deleteReturns204() throws Exception {
        mvc.perform(delete("/api/v1/spaces/1/payment-records/7")).andExpect(status().isNoContent());
        verify(service).delete(7L);
    }

    @Test
    void exportReturnsCsv() throws Exception {
        when(service.exportCsv()).thenReturn("period,paid_on,name,type,amount,currency\n");

        mvc.perform(get("/api/v1/spaces/1/payment-records/export.csv"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", startsWith("text/csv")))
                .andExpect(content().string("period,paid_on,name,type,amount,currency\n"));
    }
}
