package dev.luigrocha.finance.schedule;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.common.config.SecurityConfig;
import dev.luigrocha.finance.support.AnySpaceMember;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ScheduledPaymentController.class)
@Import({SecurityConfig.class, AnySpaceMember.class})
@ActiveProfiles("test")
class ScheduledPaymentControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ScheduledPaymentService service;

    @Test
    void createReturns201() throws Exception {
        when(service.create(any())).thenReturn(new ScheduledPaymentDto(5L, "Tarjeta Santander", 7,
                new BigDecimal("5000.00"), CurrencyCode.BRL, 1L, PaymentType.CARD_BILL, null));

        mvc.perform(post("/api/v1/spaces/1/scheduled-payments").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Tarjeta Santander","dayOfMonth":7,"amount":5000.00,
                         "currency":"BRL","accountId":1,"type":"CARD_BILL"}"""))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/spaces/1/scheduled-payments/5"))
                .andExpect(jsonPath("$.type").value("CARD_BILL"))
                .andExpect(jsonPath("$.dayOfMonth").value(7))
                .andExpect(jsonPath("$.paidThisMonth").value(nullValue()));
    }

    @Test
    void dayOfMonthMustBeValid() throws Exception {
        mvc.perform(post("/api/v1/spaces/1/scheduled-payments").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Rent","dayOfMonth":32,"amount":10,"currency":"BRL","type":"RENT"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void deleteReturns204() throws Exception {
        mvc.perform(delete("/api/v1/spaces/1/scheduled-payments/5")).andExpect(status().isNoContent());
        verify(service).delete(5L);
    }
}
