package dev.luigrocha.finance.statement.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.error.UnsupportedStatementLayoutException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.support.Fixtures;
import dev.luigrocha.finance.transaction.TransactionKind;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class SantanderStatementParserTest {

    private final SantanderStatementParser parser = new SantanderStatementParser();
    private final ParsedStatement statement = parser.parse(Fixtures.text("santander-2026-12.txt"));

    @Test
    void supportsOnlySantander() {
        assertThat(parser.supports(Institution.SANTANDER)).isTrue();
        assertThat(parser.supports(Institution.NUBANK)).isFalse();
    }

    @Test
    void parsesHeader() {
        assertThat(statement.currency()).isEqualTo(CurrencyCode.BRL);
        assertThat(statement.total()).isEqualByComparingTo("2464.20");
        assertThat(statement.previousBalance()).isEqualByComparingTo("5000.00");
        assertThat(statement.dueDate()).isEqualTo(LocalDate.of(2026, 12, 7));
        assertThat(statement.closingDate()).isEqualTo(LocalDate.of(2026, 11, 30));
    }

    @Test
    void parsesEveryMovementAndReconciles() {
        assertThat(statement.transactions()).hasSize(14);
        assertThat(statement.isReconciled()).isTrue();
        assertThat(statement.warnings()).isEmpty();
    }

    @Test
    void detectsPaymentsRefundsFeesAndInterest() {
        assertThat(find("PAGAMENTO DE FATURA").kind()).isEqualTo(TransactionKind.PAYMENT);
        assertThat(find("PAGAMENTO DE FATURA").amount()).isEqualByComparingTo("-5000.00");
        assertThat(find("ESTORNO LOJA EXEMPLO").kind()).isEqualTo(TransactionKind.REFUND);
        assertThat(find("IOF COMPRA INTERNACIONAL").kind()).isEqualTo(TransactionKind.FEE);
        assertThat(find("ANUIDADE DIFERENCIADA").kind()).isEqualTo(TransactionKind.FEE);
        assertThat(find("JUROS DE ROTATIVO").kind()).isEqualTo(TransactionKind.INTEREST);
        assertThat(find("LATAM AIRLINES").amount()).isEqualByComparingTo(new BigDecimal("1234.56"));
    }

    @Test
    void parsesBothInstallmentNotationsAndBooksInstallmentInBillingMonth() {
        ParsedTransaction amazon = find("AMAZON MARKETPLACE");
        assertThat(amazon.installmentNumber()).isEqualTo(6);
        assertThat(amazon.installmentTotal()).isEqualTo(6);
        assertThat(amazon.kind()).isEqualTo(TransactionKind.INSTALLMENT);
        assertThat(amazon.date()).isEqualTo(LocalDate.of(2026, 11, 12)); // bought 12/06, 6th installment

        ParsedTransaction magazine = find("MAGAZINE EXEMPLO");
        assertThat(magazine.installmentNumber()).isEqualTo(2);
        assertThat(magazine.installmentTotal()).isEqualTo(10);
        assertThat(magazine.date()).isEqualTo(LocalDate.of(2026, 11, 15));

        ParsedTransaction renner = find("RENNER SHOPPING DEMO");
        assertThat(renner.kind()).isEqualTo(TransactionKind.NEW_INSTALLMENT_PURCHASE);
        assertThat(renner.date()).isEqualTo(LocalDate.of(2026, 11, 20));
    }

    @Test
    void infersPreviousYearForMonthsAfterDueMonth() {
        String text = """
                Saldo anterior R$ 0,00
                Total a Pagar R$ 10,00
                Vencimento 07/01/2027
                28/12 UBER *TRIP 10,00
                """;
        ParsedStatement s = parser.parse(text);
        assertThat(s.transactions().getFirst().date()).isEqualTo(LocalDate.of(2026, 12, 28));
    }

    @Test
    void flagsReconciliationMismatchWhenALineIsMissing() {
        String text = Fixtures.text("santander-2026-12.txt").replace("21/11 NETFLIX.COM 55,90\n", "");
        ParsedStatement s = parser.parse(text);
        assertThat(s.isReconciled()).isFalse();
        assertThat(s.expectedTotal()).isEqualByComparingTo("2408.30");
    }

    @Test
    void rejectsOtherLayouts() {
        assertThatThrownBy(() -> parser.parse(Fixtures.text("diners-ec-2026-08.txt")))
                .isInstanceOf(UnsupportedStatementLayoutException.class)
                .hasMessageContaining("Total a Pagar");
    }

    private ParsedTransaction find(String description) {
        return statement.transactions().stream()
                .filter(t -> t.description().equals(description))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No transaction " + description));
    }
}
