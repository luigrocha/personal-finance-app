package dev.luigrocha.finance.account;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.luigrocha.finance.common.config.SecurityConfig;
import dev.luigrocha.finance.support.AnySpaceMember;
import dev.luigrocha.finance.common.money.CurrencyCode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AccountController.class)
@Import({SecurityConfig.class, AnySpaceMember.class})
@ActiveProfiles("test")
class AccountControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AccountService service;

    @Test
    void createsAccount() throws Exception {
        when(service.create(any())).thenReturn(new AccountDto(7L, "Santander Unique", AccountType.CREDIT_CARD,
                Institution.SANTANDER, CurrencyCode.BRL, AccountOwner.SELF));

        mvc.perform(post("/api/v1/spaces/1/accounts").contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Santander Unique","type":"CREDIT_CARD","institution":"SANTANDER","currency":"BRL"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.owner").value("SELF"));
    }

    @Test
    void rejectsMissingName() throws Exception {
        mvc.perform(post("/api/v1/spaces/1/accounts").contentType(MediaType.APPLICATION_JSON).content("""
                        {"type":"CREDIT_CARD","institution":"SANTANDER","currency":"BRL"}"""))
                .andExpect(status().isBadRequest());
    }
}
