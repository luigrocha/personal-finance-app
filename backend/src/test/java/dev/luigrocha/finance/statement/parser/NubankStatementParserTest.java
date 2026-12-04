package dev.luigrocha.finance.statement.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.luigrocha.finance.common.error.UnsupportedStatementLayoutException;
import dev.luigrocha.finance.support.Fixtures;
import dev.luigrocha.finance.transaction.TransactionKind;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class NubankStatementParserTest {

    private final NubankStatementParser parser = new NubankStatementParser();
    private final ParsedStatement statement = parser.parse(Fixtures.text("nubank-2026-11.txt"));

    @Test
    void parsesHeader() {
        assertThat(statement.total()).isEqualByComparingTo("1702.32");
        assertThat(statement.dueDate()).isEqualTo(LocalDate.of(2026, 11, 23));
        assertThat(statement.closingDate()).isEqualTo(LocalDate.of(2026, 11, 16));
        assertThat(statement.previousBalance()).isEqualByComparingTo("1512.40");
    }

    @Test
    void parsesTransactionsIgnoringSummaryLinesAndReconciles() {
        assertThat(statement.transactions()).hasSize(10);
        assertThat(statement.isReconciled()).isTrue();
    }

    @Test
    void handlesUnicodeMinusMaskedCardAndPortugueseMonths() {
        ParsedTransaction payment = find("Pagamento em 09 OUT");
        assertThat(payment.kind()).isEqualTo(TransactionKind.PAYMENT);
        assertThat(payment.amount()).isEqualByComparingTo("-1512.40");
        assertThat(payment.date()).isEqualTo(LocalDate.of(2026, 10, 9));

        assertThat(find("Estorno Loja Exemplo").kind()).isEqualTo(TransactionKind.REFUND);
        assertThat(find("IOF de compra internacional").kind()).isEqualTo(TransactionKind.FEE);
        assertThat(find("Booking.com").amount()).isEqualByComparingTo("1200.00");
        assertThat(find("Drogaria Exemplo").date()).isEqualTo(LocalDate.of(2026, 11, 2));
    }

    @Test
    void parsesParcelaNotation() {
        ParsedTransaction last = find("Loja Exemplo");
        assertThat(last.installmentNumber()).isEqualTo(3);
        assertThat(last.installmentTotal()).isEqualTo(3);
        assertThat(last.kind()).isEqualTo(TransactionKind.INSTALLMENT);

        ParsedTransaction first = find("Shopee *Lojademo");
        assertThat(first.kind()).isEqualTo(TransactionKind.NEW_INSTALLMENT_PURCHASE);
        assertThat(first.installmentTotal()).isEqualTo(4);
    }

    @Test
    void decemberPurchasesOnAJanuaryBillBelongToThePreviousYear() {
        String text = """
                Esta é a sua fatura de janeiro, no valor de R$ 20,00
                Data de vencimento: 10 JAN 2027
                20 DEZ •••• 0000 Spotify R$ 20,00
                """;
        assertThat(parser.parse(text).transactions().getFirst().date()).isEqualTo(LocalDate.of(2026, 12, 20));
    }

    @Test
    void rejectsOtherLayouts() {
        assertThatThrownBy(() -> parser.parse(Fixtures.text("santander-2026-12.txt")))
                .isInstanceOf(UnsupportedStatementLayoutException.class);
    }

    private ParsedTransaction find(String description) {
        return statement.transactions().stream()
                .filter(t -> t.description().equals(description))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No transaction " + description));
    }
}
