package dev.luigrocha.finance.statement.parser;

import dev.luigrocha.finance.common.error.UnsupportedStatementLayoutException;
import dev.luigrocha.finance.transaction.TransactionKind;
import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Month;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared helpers for Latin-American statement layouts (comma decimals, localized month names). */
public final class ParsingSupport {

    /** Amount in pt-BR / es-EC format: {@code 1.234,56}. */
    public static final String AMOUNT = "\\d{1,3}(?:\\.\\d{3})*,\\d{2}";

    private static final Map<String, Month> PT_MONTHS = Map.ofEntries(
            Map.entry("JAN", Month.JANUARY), Map.entry("FEV", Month.FEBRUARY), Map.entry("MAR", Month.MARCH),
            Map.entry("ABR", Month.APRIL), Map.entry("MAI", Month.MAY), Map.entry("JUN", Month.JUNE),
            Map.entry("JUL", Month.JULY), Map.entry("AGO", Month.AUGUST), Map.entry("SET", Month.SEPTEMBER),
            Map.entry("OUT", Month.OCTOBER), Map.entry("NOV", Month.NOVEMBER), Map.entry("DEZ", Month.DECEMBER));

    private static final Map<String, Month> ES_MONTHS = Map.ofEntries(
            Map.entry("ENE", Month.JANUARY), Map.entry("FEB", Month.FEBRUARY), Map.entry("MAR", Month.MARCH),
            Map.entry("ABR", Month.APRIL), Map.entry("MAY", Month.MAY), Map.entry("MYO", Month.MAY),
            Map.entry("JUN", Month.JUNE), Map.entry("JUL", Month.JULY), Map.entry("AGO", Month.AUGUST),
            Map.entry("SEP", Month.SEPTEMBER), Map.entry("SET", Month.SEPTEMBER), Map.entry("OCT", Month.OCTOBER),
            Map.entry("NOV", Month.NOVEMBER), Map.entry("DIC", Month.DECEMBER));

    private static final Pattern PAYMENT = Pattern.compile(
            "\\bPAGAMENTO\\b|\\bPAGO\\b|\\bPAYMENT\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern INTEREST = Pattern.compile(
            "\\bJUROS\\b|\\bINTERES(ES)?\\b|\\bMORA\\b|\\bINT\\.\\s", Pattern.CASE_INSENSITIVE);
    private static final Pattern FEE = Pattern.compile(
            "\\bIOF\\b|\\bANUIDADE\\b|\\bTARIFA\\b|\\bMULTA\\b|\\bCOMISION\\b|\\bENCARGOS?\\b"
                    + "|\\bIMPUESTO\\b|\\bRET IVA\\b", Pattern.CASE_INSENSITIVE);

    private ParsingSupport() {
    }

    /** Parses {@code 1.234,56} (optionally prefixed by a minus sign) into {@code 1234.56}. */
    public static BigDecimal parseAmount(String raw) {
        String cleaned = raw.replace("R$", "").replace("$", "").replace('−', '-').replaceAll("\\s", "");
        boolean negative = cleaned.startsWith("-");
        cleaned = cleaned.replace("-", "").replace(".", "").replace(',', '.');
        BigDecimal value = new BigDecimal(cleaned).setScale(2);
        return negative ? value.negate() : value;
    }

    public static Month portugueseMonth(String abbreviation) {
        return month(PT_MONTHS, abbreviation);
    }

    public static Month spanishMonth(String abbreviation) {
        return month(ES_MONTHS, abbreviation);
    }

    private static Month month(Map<String, Month> months, String abbreviation) {
        Month m = months.get(abbreviation.toUpperCase(Locale.ROOT));
        if (m == null) {
            throw new UnsupportedStatementLayoutException("Unknown month abbreviation '" + abbreviation + "'");
        }
        return m;
    }

    /**
     * Statement lines carry only day and month. The year is that of the reference date (due/closing date),
     * or the previous year when the month is after the reference month (e.g. a December purchase on a
     * January bill).
     */
    public static LocalDate inferDate(int day, int month, LocalDate reference) {
        int year = month > reference.getMonthValue() ? reference.getYear() - 1 : reference.getYear();
        try {
            return LocalDate.of(year, month, day);
        } catch (DateTimeException ex) {
            throw new UnsupportedStatementLayoutException("Invalid date %02d/%02d in statement".formatted(day, month));
        }
    }

    /**
     * Derives the transaction kind from description, sign and installment information.
     * Fees/interest/payments take precedence over installment notation.
     */
    public static TransactionKind classify(String description, BigDecimal amount, Integer installmentNumber) {
        if (PAYMENT.matcher(description).find()) {
            return TransactionKind.PAYMENT;
        }
        if (INTEREST.matcher(description).find()) {
            return TransactionKind.INTEREST;
        }
        if (FEE.matcher(description).find()) {
            return TransactionKind.FEE;
        }
        if (amount.signum() < 0) {
            return TransactionKind.REFUND;
        }
        if (installmentNumber != null) {
            return installmentNumber == 1 ? TransactionKind.NEW_INSTALLMENT_PURCHASE : TransactionKind.INSTALLMENT;
        }
        return TransactionKind.PURCHASE;
    }

    /** Splits PDF text into trimmed, whitespace-normalized, non-empty lines. */
    public static List<String> lines(String text) {
        return Arrays.stream(text.split("\\R"))
                .map(l -> l.replace(' ', ' ').replaceAll("[ \\t]+", " ").trim())
                .filter(l -> !l.isEmpty())
                .toList();
    }

    /** Finds the first match of {@code pattern} anywhere in {@code text}. */
    public static Optional<Matcher> find(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() ? Optional.of(m) : Optional.empty();
    }

    /** Like {@link #find} but a missing match means the document is not in the expected layout. */
    public static Matcher require(Pattern pattern, String text, String institution, String field) {
        return find(pattern, text).orElseThrow(() -> new UnsupportedStatementLayoutException(
                "Could not find '%s' in %s statement".formatted(field, institution)));
    }

    /** Valid installment notation: 1 <= number <= total and total > 1. */
    public static boolean isValidInstallment(int number, int total) {
        return total > 1 && number >= 1 && number <= total;
    }
}
