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
 * Nubank credit-card statement.
 *
 * <pre>
 * Esta é a sua fatura de novembro, no valor de R$ 1.234,56
 * Data de vencimento: 23 NOV 2026
 * Fatura anterior R$ 1.512,40
 * 15 OUT •••• 0000 Loja Exemplo - Parcela 3/3 R$ 99,98
 * 09 OUT Pagamento em 09 OUT −R$ 1.512,40
 * </pre>
 *
 * Nubank prints installments with the billing-cycle date, so dates are kept as printed.
 */
@Component
public class NubankStatementParser implements StatementParser {

    private static final String NAME = "Nubank";
    private static final String PT_MONTH = "(JAN|FEV|MAR|ABR|MAI|JUN|JUL|AGO|SET|OUT|NOV|DEZ)";

    private static final Pattern TOTAL = Pattern.compile(
            "no valor de\\s*R\\$\\s*(" + AMOUNT + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern DUE_DATE = Pattern.compile(
            "Data de vencimento\\s*:?\\s*(\\d{1,2})\\s+" + PT_MONTH + "\\s+(\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern CLOSING_DATE = Pattern.compile(
            "Data de fechamento\\s*:?\\s*(\\d{1,2})\\s+" + PT_MONTH + "\\s+(\\d{4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern PREVIOUS_BALANCE = Pattern.compile(
            "Fatura anterior\\s*R\\$\\s*(" + AMOUNT + ")", Pattern.CASE_INSENSITIVE);
    private static final Pattern LINE = Pattern.compile(
            "^(\\d{2})\\s+" + PT_MONTH + "\\s+(?:[•*]{2,}\\s*\\d{4}\\s+)?(.+?)\\s+([−-])?\\s*R\\$\\s*(" + AMOUNT + ")$");
    private static final Pattern INSTALLMENT = Pattern.compile(
            "\\s+-\\s+Parcela\\s+(\\d{1,2})/(\\d{1,2})$", Pattern.CASE_INSENSITIVE);

    @Override
    public boolean supports(Institution institution) {
        return institution == Institution.NUBANK;
    }

    @Override
    public ParsedStatement parse(String text) {
        BigDecimal total = ParsingSupport.parseAmount(
                ParsingSupport.require(TOTAL, text, NAME, "no valor de R$").group(1));
        LocalDate dueDate = toDate(ParsingSupport.require(DUE_DATE, text, NAME, "Data de vencimento"));
        LocalDate closingDate = ParsingSupport.find(CLOSING_DATE, text).map(NubankStatementParser::toDate).orElse(null);
        BigDecimal previous = ParsingSupport.find(PREVIOUS_BALANCE, text)
                .map(m -> ParsingSupport.parseAmount(m.group(1))).orElse(null);

        List<String> warnings = new ArrayList<>();
        if (previous == null) {
            warnings.add("'Fatura anterior' not found; assuming 0 for reconciliation");
        }

        List<ParsedTransaction> transactions = new ArrayList<>();
        for (String line : ParsingSupport.lines(text)) {
            Matcher m = LINE.matcher(line);
            if (m.matches()) {
                transactions.add(toTransaction(m, dueDate));
            }
        }
        if (transactions.isEmpty()) {
            warnings.add("No transaction lines found");
        }
        return new ParsedStatement(Institution.NUBANK, CurrencyCode.BRL, dueDate, closingDate, total, previous,
                transactions, warnings);
    }

    private static LocalDate toDate(Matcher m) {
        return LocalDate.of(Integer.parseInt(m.group(3)), ParsingSupport.portugueseMonth(m.group(2)),
                Integer.parseInt(m.group(1)));
    }

    private static ParsedTransaction toTransaction(Matcher m, LocalDate dueDate) {
        int day = Integer.parseInt(m.group(1));
        int month = ParsingSupport.portugueseMonth(m.group(2)).getValue();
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
        return new ParsedTransaction(ParsingSupport.inferDate(day, month, dueDate), description, amount,
                number, totalInstallments, ParsingSupport.classify(description, amount, number));
    }
}
