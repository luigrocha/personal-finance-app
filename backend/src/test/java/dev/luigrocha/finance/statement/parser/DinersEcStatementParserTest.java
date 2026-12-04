package dev.luigrocha.finance.statement.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.luigrocha.finance.common.error.UnsupportedStatementLayoutException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.support.Fixtures;
import dev.luigrocha.finance.transaction.TransactionKind;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DinersEcStatementParserTest {

    private final DinersEcStatementParser parser = new DinersEcStatementParser();
    private final ParsedStatement statement = parser.parse(Fixtures.text("diners-ec-2026-08.txt"));

    @Test
    void parsesSpanishHeaderInUsd() {
        assertThat(statement.currency()).isEqualTo(CurrencyCode.USD);
        assertThat(statement.closingDate()).isEqualTo(LocalDate.of(2026, 8, 19));
        assertThat(statement.dueDate()).isEqualTo(LocalDate.of(2026, 9, 4));
        assertThat(statement.total()).isEqualByComparingTo("283.58");
        assertThat(statement.previousBalance()).isEqualByComparingTo("612.45");
    }

    @Test
    void parsesAllLinesAndReconciles() {
        assertThat(statement.transactions()).hasSize(8);
        assertThat(statement.isReconciled()).isTrue();
    }

    @Test
    void deferredLinesUseInstallmentAmountNotRemainingBalance() {
        ParsedTransaction amazon = find("AMAZON.COM");
        assertThat(amazon.amount()).isEqualByComparingTo("62.16");
        assertThat(amazon.installmentNumber()).isEqualTo(6);
        assertThat(amazon.installmentTotal()).isEqualTo(12);
        assertThat(amazon.kind()).isEqualTo(TransactionKind.INSTALLMENT);
        assertThat(amazon.date()).isEqualTo(LocalDate.of(2026, 8, 5));

        assertThat(find("FERRETERIA DEMO").kind()).isEqualTo(TransactionKind.NEW_INSTALLMENT_PURCHASE);
    }

    @Test
    void classifiesPaymentAndInterest() {
        assertThat(find("PAGO RECIBIDO GRACIAS").kind()).isEqualTo(TransactionKind.PAYMENT);
        assertThat(find("INTERES FINANCIAMIENTO").kind()).isEqualTo(TransactionKind.INTEREST);
        assertThat(find("SUPERMAXI CUMBAYA").kind()).isEqualTo(TransactionKind.PURCHASE);
    }

    @Test
    void acceptsMyoAbbreviationForMay() {
        String text = """
                FECHA DE CORTE: 19/MYO/2026
                Fecha maxima de pago: 04 JUN 2026
                VALOR TOTAL A PAGAR 10,00
                02/05 SUPERMAXI 10,00
                """;
        ParsedStatement s = parser.parse(text);
        assertThat(s.closingDate()).isEqualTo(LocalDate.of(2026, 5, 19));
        assertThat(s.warnings()).anyMatch(w -> w.contains("SALDO ANTERIOR"));
    }

    @Test
    void parsesRealLayoutWithSeparatedHeaderValues() {
        ParsedStatement s = parser.parse(Fixtures.text("diners-ec-2026-11.txt"));
        assertThat(s.closingDate()).isEqualTo(LocalDate.of(2026, 11, 19));
        assertThat(s.dueDate()).isEqualTo(LocalDate.of(2026, 12, 8));
        assertThat(s.total()).isEqualByComparingTo("162.00");
        assertThat(s.previousBalance()).isEqualByComparingTo("400.00");
    }

    @Test
    void realLayoutDoesNotDoubleCountPerClientAndForeignSummaries() {
        ParsedStatement s = parser.parse(Fixtures.text("diners-ec-2026-11.txt"));
        assertThat(s.transactions()).hasSize(10);
        assertThat(s.isReconciled()).isTrue();
        assertThat(s.transactions().stream().filter(t -> t.description().startsWith("Servicio nube demo")))
                .hasSize(1);
    }

    @Test
    void realLayoutParsesVoucherNumbersFeesAndTrailingMinusCredits() {
        ParsedStatement s = parser.parse(Fixtures.text("diners-ec-2026-11.txt"));
        ParsedTransaction deferred = findIn(s, "DIFERIDO INTERNACIONAL ONLINE");
        assertThat(deferred.amount()).isEqualByComparingTo("100.00");
        assertThat(deferred.installmentNumber()).isEqualTo(5);
        assertThat(deferred.installmentTotal()).isEqualTo(12);
        assertThat(deferred.date()).isEqualTo(LocalDate.of(2026, 10, 14));
        assertThat(findIn(s, "AEROLINEA DEMO").kind()).isEqualTo(TransactionKind.NEW_INSTALLMENT_PURCHASE);

        assertThat(findIn(s, "INT. MORA").kind()).isEqualTo(TransactionKind.INTEREST);
        assertThat(findIn(s, "INT. MORA").amount()).isEqualByComparingTo("0.20");
        assertThat(findIn(s, "INT. FINANCIAMIENTO").kind()).isEqualTo(TransactionKind.INTEREST);
        assertThat(findIn(s, "IMPUESTO CONTRIBUCION SOLCA").kind()).isEqualTo(TransactionKind.FEE);
        assertThat(findIn(s, "RET IVA SERV DIGITAL 100%").kind()).isEqualTo(TransactionKind.FEE);

        ParsedTransaction payment = findIn(s, "SU PAGO \"MUCHAS GRACIAS\"");
        assertThat(payment.amount()).isEqualByComparingTo("-400.00");
        assertThat(payment.kind()).isEqualTo(TransactionKind.PAYMENT);
        ParsedTransaction reversal = findIn(s, "REVERSO TIENDA FICTICIA");
        assertThat(reversal.amount()).isEqualByComparingTo("-5.00");
        assertThat(reversal.kind()).isEqualTo(TransactionKind.REFUND);
    }

    @Test
    void rejectsOtherLayouts() {
        assertThatThrownBy(() -> parser.parse(Fixtures.text("unknown-layout.txt")))
                .isInstanceOf(UnsupportedStatementLayoutException.class);
    }

    private static ParsedTransaction findIn(ParsedStatement s, String description) {
        return s.transactions().stream()
                .filter(t -> t.description().equals(description))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No transaction " + description));
    }

    private ParsedTransaction find(String description) {
        return statement.transactions().stream()
                .filter(t -> t.description().equals(description))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No transaction " + description));
    }
}
