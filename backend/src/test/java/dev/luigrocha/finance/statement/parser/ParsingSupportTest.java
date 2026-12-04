package dev.luigrocha.finance.statement.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.luigrocha.finance.common.error.UnsupportedStatementLayoutException;
import dev.luigrocha.finance.transaction.TransactionKind;
import java.math.BigDecimal;
import java.time.Month;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.Test;

class ParsingSupportTest {

    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
        "1.234,56;1234.56",
        "0,99;0.99",
        "-45,00;-45.00",
        "−R$ 1.512,40;-1512.40",
        "R$ 12.345.678,90;12345678.90"
    })
    void parsesLatinAmericanAmounts(String raw, String expected) {
        assertThat(ParsingSupport.parseAmount(raw)).isEqualByComparingTo(expected);
    }

    @Test
    void mapsMonthAbbreviations() {
        assertThat(ParsingSupport.portugueseMonth("DEZ")).isEqualTo(Month.DECEMBER);
        assertThat(ParsingSupport.spanishMonth("MYO")).isEqualTo(Month.MAY);
        assertThat(ParsingSupport.spanishMonth("dic")).isEqualTo(Month.DECEMBER);
        assertThatThrownBy(() -> ParsingSupport.spanishMonth("XYZ"))
                .isInstanceOf(UnsupportedStatementLayoutException.class);
    }

    @ParameterizedTest
    @CsvSource({
        "PAGAMENTO DE FATURA, -100.00, , PAYMENT",
        "JUROS ROTATIVO, 10.00, , INTEREST",
        "ANUIDADE, 10.00, 2, FEE",
        "ESTORNO, -10.00, , REFUND",
        "LOJA, 10.00, 1, NEW_INSTALLMENT_PURCHASE",
        "LOJA, 10.00, 3, INSTALLMENT",
        "PAGODE BAR, 10.00, , PURCHASE"
    })
    void classifiesKinds(String description, BigDecimal amount, Integer installment, TransactionKind expected) {
        assertThat(ParsingSupport.classify(description, amount, installment)).isEqualTo(expected);
    }
}
