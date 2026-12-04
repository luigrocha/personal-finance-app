package dev.luigrocha.finance.statement.parser;

import static dev.luigrocha.finance.statement.parser.ParsingSupport.AMOUNT;

import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.error.UnsupportedStatementLayoutException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Santander Brazil credit-card statement ("fatura").
 *
 * <pre>
 * Total a Pagar R$ 3.456,78
 * Vencimento                         &lt;- the date may come a few tokens later, after other labels
 * Seu limite é 07/12/2026
 * Detalhamento da Fatura
 * DEMO USER - 4000 XXXX XXXX 0000    &lt;- one block per card (titular, then "@ NAME - card" additionals)
 * Pagamento e Demais Créditos
 * 06/11 PAGAMENTO DE FATURA -5.000,00
 * Parcelamentos
 * 2 12/06 LOJA A 06/06 129,90 3 15/10 LOJA B 02/10 249,90   &lt;- rows may be glued; "2"/"3" are icon artifacts
 * Despesas
 * 17/11 SERVICO ONLINE 62,00 10,00  &lt;- foreign purchase: R$ then US$
 * COTAÇÃO DOLAR R$ 6,2000 IOF DESPESA NO EXTERIOR 2,17
 * VALOR TOTAL 1.234,56 10,00         &lt;- per-card subtotal, ignored
 * Resumo da Fatura
 * Saldo Anterior 5.000,00
 * (+) Total Despesas/Débitos no Brasil ... (=) Saldo Desta Fatura
 * </pre>
 *
 * PDF text extraction is messy (rows glued together, labels separated from values), so rows are found
 * with a token regex anywhere inside the "Detalhamento" region rather than by fixed columns.
 * Installment lines print the original purchase date, so installment {@code n} is booked at
 * {@code purchaseDate + (n - 1) months} to land in the month it is actually billed.
 * The "Resumo da Fatura" block, when present, is used to cross-check the parsed rows.
 */
@Component
public class SantanderStatementParser implements StatementParser {

    private static final String NAME = "Santander";
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String SIGNED_AMOUNT = "-\\s?" + AMOUNT + "|" + AMOUNT;

    private static final Pattern TOTAL = Pattern.compile(
            "Total a Pagar\\s*:?\\s*R\\$\\s*(" + AMOUNT + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern SALDO_DESTA_FATURA = Pattern.compile(
            "Saldo Desta Fatura\\s*(?:R\\$)?\\s*(" + AMOUNT + ")", Pattern.CASE_INSENSITIVE);
    /** The due date is not always adjacent to its label: look a few tokens ahead and vote. */
    private static final Pattern DUE_DATE = Pattern.compile(
            "Vencimento[^\\d]{0,60}?(\\d{2}/\\d{2}/\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern CLOSING_DATE = Pattern.compile(
            "(?:Data de fechamento|fechamento|Data Documento)\\s*:?\\s*(\\d{2}/\\d{2}/\\d{4})",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern PREVIOUS_BALANCE = Pattern.compile(
            "Saldo anterior\\s*:?\\s*(?:R\\$)?\\s*(" + SIGNED_AMOUNT + ")", Pattern.CASE_INSENSITIVE);

    private static final Pattern DETAIL_START = Pattern.compile("Detalhamento da Fatura", Pattern.CASE_INSENSITIVE);
    private static final Pattern DETAIL_END = Pattern.compile("Resumo da Fatura", Pattern.CASE_INSENSITIVE);

    /**
     * One movement: {@code dd/MM DESCRIPTION [nn/mm] amount [usd]}. Found anywhere in a line, so glued rows
     * and stray icon digits before the date are tolerated. The description is lazy and stops at the first
     * (optional installment +) amount.
     */
    private static final Pattern ROW = Pattern.compile(
            "(?<![\\d/,.])(\\d{2})/(\\d{2})(?![/\\d])\\s+(\\S.*?)"
                    + "\\s+(?:PARC(?:ELA)?\\s*)?(?:(\\d{2})/(\\d{2})\\s+)?"
                    + "(" + SIGNED_AMOUNT + ")(?![\\d,])"
                    + "(?:\\s+(" + SIGNED_AMOUNT + ")(?![\\d,]))?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern FOREIGN_IOF = Pattern.compile(
            "(IOF DESPESA NO EXTERIOR)\\s*(?:R\\$)?\\s*(" + AMOUNT + ")", Pattern.CASE_INSENSITIVE);

    private static final Pattern RESUMO_BRASIL = resumo("Total Despesas/D.bitos no Brasil");
    private static final Pattern RESUMO_EXTERIOR = resumo("Total Despesas/D.bitos no Exterior");
    private static final Pattern RESUMO_PAYMENTS = resumo("Total de pagamentos");
    private static final Pattern RESUMO_CREDITS = resumo("Total de cr.ditos");

    private static Pattern resumo(String label) {
        return Pattern.compile(label + "\\s*(?:R\\$)?\\s*(" + AMOUNT + ")", Pattern.CASE_INSENSITIVE);
    }

    @Override
    public boolean supports(Institution institution) {
        return institution == Institution.SANTANDER;
    }

    @Override
    public ParsedStatement parse(String text) {
        BigDecimal total = ParsingSupport.find(TOTAL, text)
                .or(() -> ParsingSupport.find(SALDO_DESTA_FATURA, text))
                .map(m -> ParsingSupport.parseAmount(m.group(1)))
                .orElseThrow(() -> new UnsupportedStatementLayoutException(
                        "Could not find 'Total a Pagar' in %s statement".formatted(NAME)));
        LocalDate dueDate = dueDate(text);
        LocalDate closingDate = ParsingSupport.find(CLOSING_DATE, text)
                .flatMap(m -> parseDate(m.group(1))).orElse(null);
        BigDecimal previous = ParsingSupport.find(PREVIOUS_BALANCE, text)
                .map(m -> ParsingSupport.parseAmount(m.group(1))).orElse(null);

        List<String> warnings = new ArrayList<>();
        if (previous == null) {
            warnings.add("'Saldo anterior' not found; assuming 0 for reconciliation");
        }

        List<ParsedTransaction> transactions = new ArrayList<>();
        for (String line : ParsingSupport.lines(detailRegion(text))) {
            parseLine(line, dueDate, transactions);
        }
        if (transactions.isEmpty()) {
            warnings.add("No transaction lines found");
        }
        crossCheckWithResumo(text, transactions, warnings);
        return new ParsedStatement(Institution.SANTANDER, CurrencyCode.BRL, dueDate, closingDate, total, previous,
                transactions, warnings);
    }

    /** Most frequent date printed after a "Vencimento" label (the boleto repeats it). */
    private static LocalDate dueDate(String text) {
        Map<LocalDate, Integer> votes = new LinkedHashMap<>();
        Matcher m = DUE_DATE.matcher(text);
        while (m.find()) {
            parseDate(m.group(1)).ifPresent(d -> votes.merge(d, 1, Integer::sum));
        }
        return votes.entrySet().stream()
                .reduce((a, b) -> b.getValue() > a.getValue() ? b : a)
                .map(Map.Entry::getKey)
                .orElseThrow(() -> new UnsupportedStatementLayoutException(
                        "Could not find 'Vencimento' in %s statement".formatted(NAME)));
    }

    private static Optional<LocalDate> parseDate(String raw) {
        try {
            return Optional.of(LocalDate.parse(raw, DMY));
        } catch (DateTimeParseException ex) {
            return Optional.empty();
        }
    }

    /** Text between "Detalhamento da Fatura" and the following "Resumo da Fatura" (whole text if absent). */
    private static String detailRegion(String text) {
        Matcher start = DETAIL_START.matcher(text);
        if (!start.find()) {
            return text;
        }
        Matcher end = DETAIL_END.matcher(text);
        int to = end.find(start.end()) ? end.start() : text.length();
        return text.substring(start.start(), to);
    }

    private static void parseLine(String line, LocalDate dueDate, List<ParsedTransaction> out) {
        if (line.toUpperCase().startsWith("VALOR TOTAL")) {
            return; // per-card subtotal
        }
        // A foreign-purchase IOF note may share a line with the next row; handle the text before each row first
        // so the IOF gets the date of the purchase that precedes it.
        Matcher row = ROW.matcher(line);
        int cursor = 0;
        while (row.find()) {
            addForeignIof(line.substring(cursor, row.start()), dueDate, out);
            toTransaction(row, dueDate).ifPresent(out::add);
            cursor = row.end();
        }
        addForeignIof(line.substring(cursor), dueDate, out);
    }

    private static void addForeignIof(String fragment, LocalDate dueDate, List<ParsedTransaction> out) {
        Matcher iof = FOREIGN_IOF.matcher(fragment);
        while (iof.find()) {
            BigDecimal amount = ParsingSupport.parseAmount(iof.group(2));
            if (amount.signum() == 0) {
                continue;
            }
            // Charged together with the foreign purchase it follows.
            String description = iof.group(1).toUpperCase();
            out.add(new ParsedTransaction(lastDate(out, dueDate), description, amount, null, null,
                    ParsingSupport.classify(description, amount, null)));
        }
    }

    private static LocalDate lastDate(List<ParsedTransaction> out, LocalDate fallback) {
        return out.isEmpty() ? fallback : out.getLast().date();
    }

    private static Optional<ParsedTransaction> toTransaction(Matcher m, LocalDate dueDate) {
        int day = Integer.parseInt(m.group(1));
        int month = Integer.parseInt(m.group(2));
        if (day < 1 || day > 31 || month < 1 || month > 12) {
            return Optional.empty();
        }
        String description = m.group(3).trim();
        BigDecimal amount = ParsingSupport.parseAmount(m.group(6)); // group(7) = US$ value, informational
        if (amount.signum() == 0) {
            return Optional.empty(); // e.g. waived annual fee installment
        }

        Integer number = null;
        Integer totalInstallments = null;
        if (m.group(4) != null) {
            int n = Integer.parseInt(m.group(4));
            int t = Integer.parseInt(m.group(5));
            if (ParsingSupport.isValidInstallment(n, t)) {
                number = n;
                totalInstallments = t;
            } else {
                description = description + " " + m.group(4) + "/" + m.group(5);
            }
        }

        LocalDate date = ParsingSupport.inferDate(day, month, dueDate);
        if (number != null && number > 1) {
            date = date.plusMonths(number - 1L);
        }
        return Optional.of(new ParsedTransaction(date, description, amount, number, totalInstallments,
                ParsingSupport.classify(description, amount, number)));
    }

    /** Compares parsed debits/credits with the authoritative "Resumo da Fatura" figures, if printed. */
    private static void crossCheckWithResumo(String text, List<ParsedTransaction> transactions, List<String> warnings) {
        Optional<BigDecimal> brasil = amount(RESUMO_BRASIL, text);
        Optional<BigDecimal> exterior = amount(RESUMO_EXTERIOR, text);
        Optional<BigDecimal> payments = amount(RESUMO_PAYMENTS, text);
        Optional<BigDecimal> credits = amount(RESUMO_CREDITS, text);

        if (brasil.isPresent() || exterior.isPresent()) {
            BigDecimal expected = brasil.orElse(BigDecimal.ZERO).add(exterior.orElse(BigDecimal.ZERO));
            BigDecimal parsed = transactions.stream().map(ParsedTransaction::amount)
                    .filter(a -> a.signum() > 0).reduce(BigDecimal.ZERO, BigDecimal::add);
            if (parsed.subtract(expected).abs().compareTo(ParsedStatement.RECONCILIATION_TOLERANCE) > 0) {
                warnings.add("Parsed debits %s differ from 'Resumo da Fatura' debits %s".formatted(parsed, expected));
            }
        }
        if (payments.isPresent() || credits.isPresent()) {
            BigDecimal expected = payments.orElse(BigDecimal.ZERO).add(credits.orElse(BigDecimal.ZERO));
            BigDecimal parsed = transactions.stream().map(ParsedTransaction::amount)
                    .filter(a -> a.signum() < 0).reduce(BigDecimal.ZERO, BigDecimal::add).negate();
            if (parsed.subtract(expected).abs().compareTo(ParsedStatement.RECONCILIATION_TOLERANCE) > 0) {
                warnings.add("Parsed credits %s differ from 'Resumo da Fatura' payments + credits %s"
                        .formatted(parsed, expected));
            }
        }
    }

    private static Optional<BigDecimal> amount(Pattern pattern, String text) {
        return ParsingSupport.find(pattern, text).map(m -> ParsingSupport.parseAmount(m.group(1)));
    }
}
