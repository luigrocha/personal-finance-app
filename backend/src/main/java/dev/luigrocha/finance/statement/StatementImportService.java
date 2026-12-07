package dev.luigrocha.finance.statement;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.category.CategorizationService;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.error.ConflictException;
import dev.luigrocha.finance.common.error.UnsupportedStatementLayoutException;
import dev.luigrocha.finance.statement.parser.ParsedStatement;
import dev.luigrocha.finance.statement.parser.ParsedTransaction;
import dev.luigrocha.finance.statement.parser.StatementParser;
import dev.luigrocha.finance.transaction.Transaction;
import dev.luigrocha.finance.transaction.TransactionKind;
import dev.luigrocha.finance.transaction.TransactionQueries;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Import pipeline: PDF → text (PDFBox) → bank-specific {@link StatementParser} → categorization →
 * reconciliation check → persistence of the statement and its transactions (single DB transaction).
 */
@Service
public class StatementImportService {

    private static final Logger log = LoggerFactory.getLogger(StatementImportService.class);

    private final PdfTextExtractor extractor;
    private final List<StatementParser> parsers;
    private final AccountService accounts;
    private final CategorizationService categorization;
    private final StatementRepository statements;
    private final TransactionQueries transactions;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public StatementImportService(PdfTextExtractor extractor, List<StatementParser> parsers, AccountService accounts,
                                  CategorizationService categorization, StatementRepository statements,
                                  TransactionQueries transactions, ApplicationEventPublisher events, Clock clock) {
        this.extractor = extractor;
        this.parsers = parsers;
        this.accounts = accounts;
        this.categorization = categorization;
        this.statements = statements;
        this.transactions = transactions;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public StatementSummary importPdf(byte[] pdf, Institution institution, Long accountId) {
        if (pdf == null || pdf.length == 0) {
            throw new BadRequestException("Uploaded file is empty");
        }
        Account account = accounts.require(accountId);
        StatementParser parser = parserFor(institution);
        ParsedStatement parsed = parser.parse(extractor.extract(pdf));

        if (statements.existsByAccountIdAndDueDateAndTotal(account.getId(), parsed.dueDate(), parsed.total())) {
            throw new ConflictException("A statement due on %s was already imported for account %d"
                    .formatted(parsed.dueDate(), account.getId()));
        }

        List<String> warnings = new ArrayList<>(parsed.warnings());
        if (account.getInstitution() != institution) {
            warnings.add("Account institution is %s but statement was imported as %s"
                    .formatted(account.getInstitution(), institution));
        }
        if (account.getCurrency() != parsed.currency()) {
            warnings.add("Statement currency %s differs from account currency %s"
                    .formatted(parsed.currency(), account.getCurrency()));
        }
        boolean reconciled = parsed.isReconciled();
        if (!reconciled) {
            warnings.add("Reconciliation mismatch: previous balance + movements = %s but statement total is %s"
                    .formatted(parsed.expectedTotal(), parsed.total()));
        }

        Statement statement = statements.save(new Statement(account.getId(), institution, parsed.dueDate(),
                parsed.closingDate(), parsed.total(), parsed.previousBalance(), parsed.currency(), reconciled,
                parsed.transactions().size(), warnings, clock.instant()));

        transactions.importAll(parsed.transactions().stream()
                .map(t -> toEntity(t, statement, parsed, account))
                .toList());

        events.publishEvent(new StatementImported(account.getSpaceId(), statement.getId(), account.getId(),
                parsed.transactions().size()));
        log.info("Imported {} statement {} (due {}, {} transactions, reconciled={})",
                institution, statement.getId(), parsed.dueDate(), parsed.transactions().size(), reconciled);
        return StatementSummary.from(statement);
    }

    private StatementParser parserFor(Institution institution) {
        return parsers.stream()
                .filter(p -> p.supports(institution))
                .findFirst()
                .orElseThrow(() -> new UnsupportedStatementLayoutException(
                        "No statement parser available for institution " + institution));
    }

    private Transaction toEntity(ParsedTransaction t, Statement statement, ParsedStatement parsed, Account account) {
        return Transaction.builder()
                .accountId(statement.getAccountId())
                .statementId(statement.getId())
                .date(t.date())
                .description(t.description())
                .amount(t.amount())
                .currency(parsed.currency())
                .category(categoryFor(t, account))
                .kind(t.kind())
                .installment(t.installmentNumber(), t.installmentTotal())
                // Card payments need no review; everything else lands in the "Por revisar" inbox.
                .reviewed(t.kind() == TransactionKind.PAYMENT)
                .build();
    }

    private Category categoryFor(ParsedTransaction t, Account account) {
        return switch (t.kind()) {
            case FEE, INTEREST -> Category.FEES_INTEREST;
            case PAYMENT -> Category.OTHER;
            default -> categorization.categorize(account.getSpaceId(), t.description());
        };
    }
}
