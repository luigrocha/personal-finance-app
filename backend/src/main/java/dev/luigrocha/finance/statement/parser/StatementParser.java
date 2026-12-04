package dev.luigrocha.finance.statement.parser;

import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.common.error.UnsupportedStatementLayoutException;

/**
 * Strategy for turning the plain text of a statement PDF into structured data.
 *
 * <p>Implementations are stateless Spring beans; {@code StatementImportService} picks the one that
 * {@link #supports(Institution) supports} the requested institution. To add a bank, implement this
 * interface, annotate it with {@code @Component} and add a text fixture + unit test.
 */
public interface StatementParser {

    boolean supports(Institution institution);

    /**
     * @param text text extracted from the PDF, lines sorted by position
     * @return the parsed statement (never {@code null})
     * @throws UnsupportedStatementLayoutException if the text does not look like this bank's layout
     */
    ParsedStatement parse(String text);
}
