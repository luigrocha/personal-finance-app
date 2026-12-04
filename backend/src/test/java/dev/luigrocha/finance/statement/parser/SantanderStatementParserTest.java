package dev.luigrocha.finance.statement.parser;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.error.UnsupportedStatementLayoutException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.statement.PdfTextExtractor;
import dev.luigrocha.finance.support.Fixtures;
import dev.luigrocha.finance.support.TestPdfs;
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
    void parsesRealLayoutWithMultipleCardsGluedRowsAndResumo() {
        ParsedStatement s = parser.parse(Fixtures.text("santander-multicard-2026-12.txt"));
        assertThat(s.total()).isEqualByComparingTo("1201.79");
        assertThat(s.dueDate()).isEqualTo(LocalDate.of(2026, 12, 7)); // not "Melhor dia para compras"
        assertThat(s.closingDate()).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(s.previousBalance()).isEqualByComparingTo("3000.00");
        assertThat(s.transactions()).hasSize(22); // zero-valued annual fee row skipped
        assertThat(s.isReconciled()).isTrue();
        assertThat(s.warnings()).isEmpty();
        assertThat(s.transactions().stream().filter(ParsedTransaction::hasInstallment)).hasSize(10);
        assertThat(s.transactions()).noneMatch(t -> t.description().startsWith("VALOR TOTAL"));
    }

    @Test
    void realLayoutHandlesStrayDigitsUsdColumnAndForeignIof() {
        ParsedStatement s = parser.parse(Fixtures.text("santander-multicard-2026-12.txt"));
        ParsedTransaction glued = findIn(s, "205 - LOJA ROUPA - CENTRO");
        assertThat(glued.amount()).isEqualByComparingTo("45.00");
        assertThat(glued.installmentNumber()).isEqualTo(2);
        assertThat(glued.installmentTotal()).isEqualTo(3);

        ParsedTransaction afterJurosNote = findIn(s, "VIAGEM DEMO");
        assertThat(afterJurosNote.amount()).isEqualByComparingTo("210.50");
        assertThat(afterJurosNote.date()).isEqualTo(LocalDate.of(2026, 11, 18));

        assertThat(findIn(s, "SOFTWARE* DEMO SUB").amount()).isEqualByComparingTo("62.00"); // R$, not US$
        ParsedTransaction iof = findIn(s, "IOF DESPESA NO EXTERIOR");
        assertThat(iof.amount()).isEqualByComparingTo("2.77");
        assertThat(iof.kind()).isEqualTo(TransactionKind.FEE);
        assertThat(iof.date()).isEqualTo(LocalDate.of(2026, 11, 17));
        assertThat(findIn(s, "RESTAURANTE DEMO").amount()).isEqualByComparingTo("118.00");
        assertThat(findIn(s, "BISTRO 360").amount()).isEqualByComparingTo("140.00");

        assertThat(findIn(s, "MERCADO FICTICIO").kind()).isEqualTo(TransactionKind.REFUND);
        assertThat(findIn(s, "MARKETPLACE BR").kind()).isEqualTo(TransactionKind.NEW_INSTALLMENT_PURCHASE);
        assertThat(s.transactions().stream().filter(t -> t.description().equals("LOJA DEMO SHOW"))).hasSize(2);
    }

    @Test
    void realLayoutSurvivesRowsGluedAcrossLines() {
        String text = Fixtures.text("santander-multicard-2026-12.txt");
        int start = text.indexOf("Detalhamento da Fatura");
        int end = text.indexOf("Resumo da Fatura");
        String glued = text.substring(0, start) + text.substring(start, end).replace('\n', ' ') + "\n"
                + text.substring(end);
        ParsedStatement s = parser.parse(glued);
        assertThat(s.transactions()).hasSize(22);
        assertThat(s.isReconciled()).isTrue();
    }

    @Test
    void realLayoutRoundTripsThroughPdfBox() {
        String text = new PdfTextExtractor().extract(TestPdfs.fromText(Fixtures.text("santander-multicard-2026-12.txt")));
        ParsedStatement s = parser.parse(text);
        assertThat(s.transactions()).hasSize(22);
        assertThat(s.isReconciled()).isTrue();
    }

    @Test
    void warnsWhenRowsDisagreeWithResumo() {
        String text = Fixtures.text("santander-multicard-2026-12.txt").replace("26/11 STREAMING DEMO 26,16\n", "");
        ParsedStatement s = parser.parse(text);
        assertThat(s.isReconciled()).isFalse();
        assertThat(s.warnings()).anyMatch(w -> w.contains("Resumo da Fatura"));
    }

    @Test
    void rejectsOtherLayouts() {
        assertThatThrownBy(() -> parser.parse(Fixtures.text("diners-ec-2026-08.txt")))
                .isInstanceOf(UnsupportedStatementLayoutException.class)
                .hasMessageContaining("Total a Pagar");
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
