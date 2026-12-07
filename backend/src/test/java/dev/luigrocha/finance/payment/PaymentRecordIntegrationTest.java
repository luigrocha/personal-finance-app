package dev.luigrocha.finance.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.luigrocha.finance.asset.Asset;
import dev.luigrocha.finance.asset.AssetRepository;
import dev.luigrocha.finance.asset.AssetType;
import dev.luigrocha.finance.asset.Liquidity;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.schedule.PaymentType;
import dev.luigrocha.finance.schedule.ScheduledPayment;
import dev.luigrocha.finance.schedule.ScheduledPaymentRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Flyway V4 on H2: pay, duplicate 409, paidThisMonth, asset adjustment + revert, CSV export. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PaymentRecordIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ScheduledPaymentRepository scheduled;

    @Autowired
    private AssetRepository assets;

    @Test
    void payListExportAndDelete() throws Exception {
        ScheduledPayment rent = scheduled.save(new ScheduledPayment(1L, 1L, "Rent (demo)", 7, new BigDecimal("2300.00"),
                CurrencyCode.BRL, null, PaymentType.RENT));
        Asset cash = assets.save(new Asset(1L, 1L, "Cash (demo)", AssetType.CASH, CurrencyCode.BRL,
                new BigDecimal("5000.00"), Liquidity.HIGH, LocalDate.of(2026, 1, 1)));
        String period = YearMonth.now().toString();

        String created = mvc.perform(post("/api/v1/spaces/1/scheduled-payments/" + rent.getId() + "/pay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAssetId\":" + cash.getId() + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.period").value(period))
                .andExpect(jsonPath("$.amount").value(2300.00))
                .andExpect(jsonPath("$.name").value("Rent (demo)"))
                .andReturn().getResponse().getContentAsString();
        Integer recordId = JsonPath.read(created, "$.id");
        assertThat(assets.findById(cash.getId()).orElseThrow().getValue()).isEqualByComparingTo("2700.00");

        mvc.perform(post("/api/v1/spaces/1/scheduled-payments/" + rent.getId() + "/pay"))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/v1/spaces/1/scheduled-payments/999999/pay"))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/v1/spaces/1/scheduled-payments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].paidThisMonth.recordId").value(recordId));
        mvc.perform(get("/api/v1/spaces/1/payment-records"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/v1/spaces/1/payment-records/export.csv"))
                .andExpect(status().isOk())
                .andExpect(content().string("period,paid_on,name,type,amount,currency\n"
                        + period + "," + LocalDate.now() + ",Rent (demo),RENT,2300.00,BRL\n"));

        mvc.perform(delete("/api/v1/spaces/1/payment-records/" + recordId)).andExpect(status().isNoContent());
        assertThat(assets.findById(cash.getId()).orElseThrow().getValue()).isEqualByComparingTo("5000.00");
        mvc.perform(get("/api/v1/spaces/1/scheduled-payments"))
                .andExpect(jsonPath("$[0].paidThisMonth").value(nullValue()));
        mvc.perform(delete("/api/v1/spaces/1/payment-records/" + recordId)).andExpect(status().isNotFound());
    }
}
