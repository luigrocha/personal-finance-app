package dev.luigrocha.finance.asset;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

@WebMvcTest(AssetController.class)
@Import({SecurityConfig.class, AnySpaceMember.class})
@ActiveProfiles("test")
class AssetControllerTest {

    private static final AssetDto FUND = new AssetDto(1L, "Emergency fund (CDB)", AssetType.CASH, CurrencyCode.BRL,
            new BigDecimal("21000.00"), Liquidity.HIGH, LocalDate.of(2026, 12, 2));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AssetService service;

    @Test
    void listMatchesContract() throws Exception {
        when(service.list()).thenReturn(List.of(FUND));

        mvc.perform(get("/api/v1/spaces/1/assets"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].name").value("Emergency fund (CDB)"))
                .andExpect(jsonPath("$[0].type").value("CASH"))
                .andExpect(jsonPath("$[0].currency").value("BRL"))
                .andExpect(jsonPath("$[0].value").value(21000.00))
                .andExpect(jsonPath("$[0].liquidity").value("HIGH"))
                .andExpect(jsonPath("$[0].updatedAt").value("2026-12-02"));
    }

    @Test
    void createReturns201WithLocation() throws Exception {
        when(service.create(any())).thenReturn(FUND);

        mvc.perform(post("/api/v1/spaces/1/assets").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Emergency fund (CDB)","type":"CASH","currency":"BRL","value":21000.00,
                         "liquidity":"HIGH"}"""))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/spaces/1/assets/1"))
                .andExpect(jsonPath("$.updatedAt").value("2026-12-02"));
    }

    @Test
    void createAcceptsNegativeDebt() throws Exception {
        AssetDto debt = new AssetDto(2L, "Card debt", AssetType.DEBT, CurrencyCode.BRL, new BigDecimal("-1500.00"),
                Liquidity.DEBT, LocalDate.of(2026, 12, 2));
        when(service.create(any())).thenReturn(debt);

        mvc.perform(post("/api/v1/spaces/1/assets").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Card debt","type":"DEBT","currency":"BRL","value":-1500.00,"liquidity":"DEBT"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.value").value(-1500.00));
    }

    @Test
    void invalidBodyIs400() throws Exception {
        mvc.perform(post("/api/v1/spaces/1/assets").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":" ","type":"CASH","currency":"BRL","value":10,"liquidity":"HIGH"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400));
        mvc.perform(post("/api/v1/spaces/1/assets").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Fund","type":"CASH","currency":"BRL","value":10}"""))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void debtSignMustMatchType() throws Exception {
        mvc.perform(post("/api/v1/spaces/1/assets").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Card debt","type":"DEBT","currency":"BRL","value":1500,"liquidity":"DEBT"}"""))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/spaces/1/assets").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Fund","type":"CASH","currency":"BRL","value":-1,"liquidity":"HIGH"}"""))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    @Test
    void updateReturnsTheAsset() throws Exception {
        when(service.update(eq(1L), any())).thenReturn(FUND);

        mvc.perform(put("/api/v1/spaces/1/assets/1").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Emergency fund (CDB)","type":"CASH","currency":"BRL","value":21000.00,
                         "liquidity":"HIGH"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
    }

    @Test
    void unknownIdIs404ProblemDetail() throws Exception {
        when(service.update(eq(99L), any())).thenThrow(new NotFoundException("Asset", 99L));
        doThrow(new NotFoundException("Asset", 98L)).when(service).delete(98L);

        mvc.perform(put("/api/v1/spaces/1/assets/99").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Fund","type":"CASH","currency":"BRL","value":1,"liquidity":"HIGH"}"""))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Resource not found"))
                .andExpect(jsonPath("$.detail").value("Asset 99 not found"));
        mvc.perform(delete("/api/v1/spaces/1/assets/98")).andExpect(status().isNotFound());
    }

    @Test
    void deleteReturns204() throws Exception {
        mvc.perform(delete("/api/v1/spaces/1/assets/5")).andExpect(status().isNoContent());
        verify(service).delete(5L);
    }
}
