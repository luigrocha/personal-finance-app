package dev.luigrocha.finance.statement.parser;

import static dev.luigrocha.finance.statement.parser.ParsingSupport.AMOUNT;

import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Santander Brazil credit-card statement ("fatura").
 *
 * <pre>
 * Saldo anterior R$ 5.000,00
 * Total a Pagar R$ 3.456,78
 * Vencimento
 * 07/12/2026
 * 10/11 PAGAMENTO DE FATURA -5.000,00
 * 12/06 AMAZON MARKETPLACE PARC 06/06 129,90
 * </pre>
 *
 * Installment lines print the original purchase date, so installment {@code n} is booked at
 * {@code purchaseDate + (n - 1) months} to land in the month it is actually billed.
 */
@Component
public class SantanderStatementParser implements StatementParser {

    private static final String NAME = "Santander";
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static final Pattern TOTAL = Pattern.compile(
            "Total a Pagar\\s*:?\\s*R\\$\\s*(" + AMOUNT + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern DUE_DATE = Pattern.compile(
            "Vencimento\\s*:?\\s*(\\d{2}/\\d{2}/\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern CLOSING_DATE = Pattern.compile(
            "(?:Data de )?fechamento\\s*:?\\s*(\\d{2}/\\d{2}/\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern PREVIOUS_BALANCE = Pattern.compile(
            "Saldo anterior\\s*:?\\s*(?:R\\$)?\\s*(-?\\s?" + AMOUNT + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern LINE = Pattern.compile(
            "^(\\d{2})/(\\d{2})\\s+(.+?)\\s+(-\\s?)?(" + AMOUNT + ")$");
    private static final Pattern INSTALLMENT = Pattern.compile(
            "\\s+(?:PARC(?:ELA)?\\s*)?(\\d{1,2})/(\\d{1,2})$", Pattern.CASE_INSENSITIVE);

    @Override
    public boolean supports(Institution institution) {
        return institution == Institution.SANTANDER;
    }

    @Override
    public ParsedStatement parse(String text) {
        BigDecimal total = ParsingSupport.parseAmount(ParsingSupport.require(TOTAL, text, NAME, "Total a Pagar").group(1));
        LocalDate dueDate = LocalDate.parse(ParsingSupport.require(DUE_DATE, text, NAME, "Vencimento").group(1), DMY);
        LocalDate closingDate = ParsingSupport.find(CLOSING_DATE, text)
                .map(m -> LocalDate.parse(m.group(1), DMY)).orElse(null);
        BigDecimal previous = ParsingSupport.find(PREVIOUS_BALANCE, text)
                .map(m -> ParsingSupport.parseAmount(m.group(1))).orElse(null);

        List<String> warnings = new ArrayList<>();
        if (previous == null) {
            warnings.add("'Saldo anterior' not found; assuming 0 for reconciliation");
        }

        List<ParsedTransaction> transactions = new ArrayList<>();
        for (String line : ParsingSupport.lines(text)) {
            Matcher m = LINE.matcher(line);
            if (!m.matches()) {
                continue;
            }
            transactions.add(toTransaction(m, dueDate));
        }
        if (transactions.isEmpty()) {
            warnings.add("No transaction lines found");
        }
        return new ParsedStatement(Institution.SANTANDER, CurrencyCode.BRL, dueDate, closingDate, total, previous,
                transactions, warnings);
    }

    private static ParsedTransaction toTransaction(Matcher m, LocalDate dueDate) {
        int day = Integer.parseInt(m.group(1));
        int month = Integer.parseInt(m.group(2));
        String description = m.group(3).trim();
        BigDecimal amount = ParsingSupport.parseAmount(m.group(5));
        if (m.group(4) != null) {
            amount = amount.negate();
        }

        Integer number = null;
        Integer totalInstallments = null;
        Matcher inst = INSTALLMENT.matcher(description);
        if (inst.find()) {
            int n = Integer.parseInt(inst.group(1));
            int t = Integer.parseInt(inst.group(2));
            if (ParsingSupport.isValidInstallment(n, t)) {
                number = n;
                totalInstallments = t;
                description = description.substring(0, inst.start()).trim();
            }
        }

        LocalDate date = ParsingSupport.inferDate(day, month, dueDate);
        if (number != null && number > 1) {
            date = date.plusMonths(number - 1L);
        }
        return new ParsedTransaction(date, description, amount, number, totalInstallments,
                ParsingSupport.classify(description, amount, number));
    }
}
