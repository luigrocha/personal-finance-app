package dev.luigrocha.finance.statement.parser;

import static dev.luigrocha.finance.statement.parser.ParsingSupport.AMOUNT;

import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Diners Club Ecuador statement (USD).
 *
 * <pre>
 * DEMO USER                              FECHA DE CORTE:
 * Dirección:                                 19/AGO/2026      &lt;- value on another line / column
 * SALDO ANTERIOR:   612,45
 * PAGOS/CRÉDITOS:   612,45-                                    &lt;- credits carry a trailing minus
 * Total a pagar:    283,58
 * Fecha máxima de pago: 04 SEP 2026
 * Consumo período actual
 * 05/03  7000001  AMAZON.COM  (6/12)  62,16  372,96            &lt;- date, voucher no., description, n/m, amount, pending
 * 28/07  2000001  SUPERMAXI CUMBAYA   84,32
 * Detalle débitos y créditos
 * 19/08  INT. MORA  N/D  0,20
 * 25/07  2427  SU PAGO "MUCHAS GRACIAS"  612,45-
 * Resumen consumos por cliente                                 &lt;- repeats consumptions: ignored
 * Consumo en el exterior                                       &lt;- repeats foreign consumptions: ignored
 * </pre>
 *
 * Month abbreviations are Spanish; some statements print {@code MYO} for May.
 * Deferred lines print the original purchase date (booked at {@code + (n - 1) months}).
 */
@Component
public class DinersEcStatementParser implements StatementParser {

    private static final String NAME = "Diners Ecuador";
    private static final String ES_DATE = "(\\d{1,2})[/ -]([A-Za-z]{3})[/ -](\\d{4})";

    /** Labels and values may be in different columns/lines, so allow some text in between. */
    private static final Pattern CLOSING_DATE = Pattern.compile(
            "FECHA DE CORTE\\s*:?[\\s\\S]{0,400}?" + ES_DATE, Pattern.CASE_INSENSITIVE);
    private static final Pattern EMISSION_DATE = Pattern.compile(
            "FECHA DE EMISI.N\\s*:?\\s*" + ES_DATE, Pattern.CASE_INSENSITIVE);
    private static final Pattern DUE_DATE = Pattern.compile(
            "Fecha m.xima de pago\\s*:?[\\s\\S]{0,400}?" + ES_DATE, Pattern.CASE_INSENSITIVE);
    private static final Pattern TOTAL = Pattern.compile(
            "TOTAL A PAGAR\\s*:?\\s*(?:US)?\\$?\\s*(" + AMOUNT + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern PREVIOUS_BALANCE = Pattern.compile(
            "SALDO ANTERIOR\\s*:?\\s*(?:US)?\\$?\\s*(-?" + AMOUNT + "-?)", Pattern.CASE_INSENSITIVE);

    /**
     * {@code dd/MM [voucher] DESCRIPTION [(n/m)] [N/D] amount [pending balance]}; amounts may carry a
     * leading or trailing minus.
     */
    private static final Pattern LINE = Pattern.compile(
            "^(\\d{2})/(\\d{2})\\s+(?:(\\d{3,})\\s+)?(.+?)"
                    + "(?:\\s+\\((\\d{1,2})/(\\d{1,2})\\))?(?:\\s+N/D)?"
                    + "\\s+(-?" + AMOUNT + "-?)(?:\\s+(" + AMOUNT + "))?$",
            Pattern.CASE_INSENSITIVE);

    /** Section headers where movement rows are listed. */
    private static final Pattern SECTION_START = Pattern.compile(
            "^(?:Consumo per.odo actual|Detalle d.bitos y cr.ditos|DETALLE DE MOVIMIENTOS|DETALLE DE D.BITOS"
                    + "|DETALLE DE PAGOS Y CR.DITOS)$",
            Pattern.CASE_INSENSITIVE);
    /** Sections that repeat movements in another layout (would double count) or hold unrelated tables. */
    private static final Pattern SECTION_END = Pattern.compile(
            "^(?:Resumen consumos por cliente|Consumo en el exterior|Resumen IVA servicios digitales"
                    + "|Informaci.n de tarifas y datos|Comprobante de venta)\\b.*",
            Pattern.CASE_INSENSITIVE);

    @Override
    public boolean supports(Institution institution) {
        return institution == Institution.DINERS_EC;
    }

    @Override
    public ParsedStatement parse(String text) {
        LocalDate closingDate = ParsingSupport.find(CLOSING_DATE, text)
                .or(() -> ParsingSupport.find(EMISSION_DATE, text))
                .map(DinersEcStatementParser::toDate)
                .orElseGet(() -> toDate(ParsingSupport.require(CLOSING_DATE, text, NAME, "FECHA DE CORTE")));
        LocalDate dueDate = toDate(ParsingSupport.require(DUE_DATE, text, NAME, "Fecha máxima de pago"));
        BigDecimal total = ParsingSupport.parseAmount(ParsingSupport.require(TOTAL, text, NAME, "TOTAL A PAGAR").group(1));
        BigDecimal previous = ParsingSupport.find(PREVIOUS_BALANCE, text)
                .map(m -> amount(m.group(1))).orElse(null);

        List<String> warnings = new ArrayList<>();
        if (previous == null) {
            warnings.add("'SALDO ANTERIOR' not found; assuming 0 for reconciliation");
        }

        List<String> lines = ParsingSupport.lines(text);
        // Statements without any known section header (older/simpler layouts) are scanned entirely.
        boolean active = lines.stream().noneMatch(l -> SECTION_START.matcher(l).matches());

        List<ParsedTransaction> transactions = new ArrayList<>();
        for (String line : lines) {
            if (SECTION_START.matcher(line).matches()) {
                active = true;
                continue;
            }
            if (SECTION_END.matcher(line).matches()) {
                active = false;
                continue;
            }
            if (!active) {
                continue;
            }
            Matcher m = LINE.matcher(line);
            if (m.matches()) {
                toTransaction(m, closingDate).ifPresent(transactions::add);
            }
        }
        if (transactions.isEmpty()) {
            warnings.add("No transaction lines found");
        }
        return new ParsedStatement(Institution.DINERS_EC, CurrencyCode.USD, dueDate, closingDate, total, previous,
                transactions, warnings);
    }

    private static LocalDate toDate(Matcher m) {
        int n = m.groupCount();
        return LocalDate.of(Integer.parseInt(m.group(n)), ParsingSupport.spanishMonth(m.group(n - 1)),
                Integer.parseInt(m.group(n - 2)));
    }

    /** Accepts {@code 1.234,56}, {@code -1.234,56} and {@code 1.234,56-}. */
    private static BigDecimal amount(String raw) {
        boolean trailingMinus = raw.endsWith("-");
        BigDecimal value = ParsingSupport.parseAmount(trailingMinus ? raw.substring(0, raw.length() - 1) : raw);
        return trailingMinus ? value.negate() : value;
    }

    private static Optional<ParsedTransaction> toTransaction(Matcher m, LocalDate closingDate) {
        int day = Integer.parseInt(m.group(1));
        int month = Integer.parseInt(m.group(2));
        if (day < 1 || day > 31 || month < 1 || month > 12) {
            return Optional.empty();
        }
        String description = m.group(4).trim();
        BigDecimal amount = amount(m.group(7));
        LocalDate date = ParsingSupport.inferDate(day, month, closingDate);

        Integer number = null;
        Integer total = null;
        if (m.group(5) != null) {
            int n = Integer.parseInt(m.group(5));
            int t = Integer.parseInt(m.group(6));
            if (ParsingSupport.isValidInstallment(n, t)) {
                number = n;
                total = t;
                // group(8) is the remaining deferred balance printed by Diners; it is informational only.
                date = date.plusMonths(n - 1L);
            }
        }
        return Optional.of(new ParsedTransaction(date, description, amount, number, total,
                ParsingSupport.classify(description, amount, number)));
    }
}
