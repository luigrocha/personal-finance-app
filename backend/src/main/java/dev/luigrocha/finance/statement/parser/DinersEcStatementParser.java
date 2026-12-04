package dev.luigrocha.finance.statement.parser;

import static dev.luigrocha.finance.statement.parser.ParsingSupport.AMOUNT;

import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Diners Club Ecuador statement (USD).
 *
 * <pre>
 * FECHA DE CORTE: 19/AGO/2026
 * Fecha máxima de pago: 04 SEP 2026
 * SALDO ANTERIOR 612,45
 * VALOR TOTAL A PAGAR 1.034,72
 * 05/03 AMAZON.COM (6/12) 62,16 372,96     &lt;- deferred: installment, remaining balance
 * 28/07 SUPERMAXI CUMBAYA 84,32
 * </pre>
 *
 * Month abbreviations are Spanish; some statements print {@code MYO} for May.
 * Deferred lines print the original purchase date (booked at {@code + (n - 1) months}).
 */
@Component
public class DinersEcStatementParser implements StatementParser {

    private static final String NAME = "Diners Ecuador";
    private static final String ES_MONTH = "([A-Za-z]{3})";

    private static final Pattern CLOSING_DATE = Pattern.compile(
            "FECHA DE CORTE\\s*:?\\s*(\\d{1,2})[/ -]" + ES_MONTH + "[/ -](\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern DUE_DATE = Pattern.compile(
            "Fecha m.xima de pago\\s*:?\\s*(\\d{1,2})[/ -]" + ES_MONTH + "[/ -](\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern TOTAL = Pattern.compile(
            "TOTAL A PAGAR\\s*:?\\s*(?:US)?\\$?\\s*(" + AMOUNT + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern PREVIOUS_BALANCE = Pattern.compile(
            "SALDO ANTERIOR\\s*:?\\s*(?:US)?\\$?\\s*(-?" + AMOUNT + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern DEFERRED_LINE = Pattern.compile(
            "^(\\d{2})/(\\d{2})\\s+(.+?)\\s+\\((\\d{1,2})/(\\d{1,2})\\)\\s+(" + AMOUNT + ")\\s+(" + AMOUNT + ")$");
    private static final Pattern LINE = Pattern.compile(
            "^(\\d{2})/(\\d{2})\\s+(.+?)\\s+(-?" + AMOUNT + ")$");

    @Override
    public boolean supports(Institution institution) {
        return institution == Institution.DINERS_EC;
    }

    @Override
    public ParsedStatement parse(String text) {
        LocalDate closingDate = toDate(ParsingSupport.require(CLOSING_DATE, text, NAME, "FECHA DE CORTE"));
        LocalDate dueDate = toDate(ParsingSupport.require(DUE_DATE, text, NAME, "Fecha máxima de pago"));
        BigDecimal total = ParsingSupport.parseAmount(ParsingSupport.require(TOTAL, text, NAME, "TOTAL A PAGAR").group(1));
        BigDecimal previous = ParsingSupport.find(PREVIOUS_BALANCE, text)
                .map(m -> ParsingSupport.parseAmount(m.group(1))).orElse(null);

        List<String> warnings = new ArrayList<>();
        if (previous == null) {
            warnings.add("'SALDO ANTERIOR' not found; assuming 0 for reconciliation");
        }

        List<ParsedTransaction> transactions = new ArrayList<>();
        for (String line : ParsingSupport.lines(text)) {
            Matcher deferred = DEFERRED_LINE.matcher(line);
            if (deferred.matches()) {
                transactions.add(toDeferred(deferred, closingDate));
                continue;
            }
            Matcher plain = LINE.matcher(line);
            if (plain.matches()) {
                transactions.add(toPlain(plain, closingDate));
            }
        }
        if (transactions.isEmpty()) {
            warnings.add("No transaction lines found");
        }
        return new ParsedStatement(Institution.DINERS_EC, CurrencyCode.USD, dueDate, closingDate, total, previous,
                transactions, warnings);
    }

    private static LocalDate toDate(Matcher m) {
        return LocalDate.of(Integer.parseInt(m.group(3)), ParsingSupport.spanishMonth(m.group(2)),
                Integer.parseInt(m.group(1)));
    }

    private static ParsedTransaction toPlain(Matcher m, LocalDate closingDate) {
        String description = m.group(3).trim();
        BigDecimal amount = ParsingSupport.parseAmount(m.group(4));
        LocalDate date = ParsingSupport.inferDate(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), closingDate);
        return new ParsedTransaction(date, description, amount, null, null,
                ParsingSupport.classify(description, amount, null));
    }

    private static ParsedTransaction toDeferred(Matcher m, LocalDate closingDate) {
        String description = m.group(3).trim();
        int number = Integer.parseInt(m.group(4));
        int total = Integer.parseInt(m.group(5));
        BigDecimal amount = ParsingSupport.parseAmount(m.group(6));
        LocalDate date = ParsingSupport.inferDate(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), closingDate);
        if (!ParsingSupport.isValidInstallment(number, total)) {
            return new ParsedTransaction(date, description, amount, null, null,
                    ParsingSupport.classify(description, amount, null));
        }
        // group(7) is the remaining deferred balance printed by Diners; it is informational only.
        return new ParsedTransaction(date.plusMonths(number - 1L), description, amount, number, total,
                ParsingSupport.classify(description, amount, number));
    }
}
