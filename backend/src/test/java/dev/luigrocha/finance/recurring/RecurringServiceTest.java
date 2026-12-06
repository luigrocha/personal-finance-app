package dev.luigrocha.finance.recurring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.transaction.Transaction;
import dev.luigrocha.finance.transaction.TransactionKind;
import dev.luigrocha.finance.transaction.TransactionRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RecurringServiceTest {

    private static final Clock DEC_10_2026 = Clock.fixed(Instant.parse("2026-12-10T12:00:00Z"), ZoneOffset.UTC);

    private final TransactionRepository repository = mock(TransactionRepository.class);
    private final AccountService accounts = mock(AccountService.class);
    private final List<Transaction> rows = new ArrayList<>();
    private RecurringService service;

    @BeforeEach
    void setUp() {
        Account own = mock(Account.class);
        when(own.getId()).thenReturn(1L);
        when(accounts.currentUserAccounts()).thenReturn(List.of(own));
        when(repository.findByAccountIdInAndDateBetweenAndKindNot(anyCollection(), any(), any(), any()))
                .thenReturn(rows);
        service = new RecurringService(repository, accounts, new FxConverter(new BigDecimal("5.00")), DEC_10_2026);
    }

    @Test
    void detectsAStableMonthlyChargeAndItsPriceIncrease() {
        for (int m = 7; m <= 11; m++) {
            rows.add(purchase("NETFLIX.COM", LocalDate.of(2026, m, 6), "39.90"));
        }
        rows.add(purchase("NETFLIX COM", LocalDate.of(2026, 12, 6), "44.90"));

        RecurringReport report = service.detect(6);

        assertThat(report.charges()).hasSize(1);
        RecurringCharge netflix = report.charges().getFirst();
        assertThat(netflix.key()).isEqualTo("NETFLIX");
        assertThat(netflix.months()).isEqualTo(6);
        assertThat(netflix.amount()).isEqualByComparingTo("44.90");
        assertThat(netflix.previousAmount()).isEqualByComparingTo("39.90");
        assertThat(netflix.priceChange()).isEqualByComparingTo("0.1253");
        assertThat(netflix.missing()).isFalse();
        assertThat(report.monthlyTotal()).isEqualByComparingTo("44.90");
        assertThat(report.annualTotal()).isEqualByComparingTo("538.80");
        assertThat(report.priceIncreases()).isEqualTo(1);
    }

    @Test
    void addsSeveralChargesOfTheSameMonthAndConvertsUsd() {
        for (int m = 9; m <= 11; m++) {
            rows.add(purchase("UBER *ONE MEMBERSHIP", LocalDate.of(2026, m, 3), "19.90"));
            rows.add(purchase("UBER *ONE PENDING", LocalDate.of(2026, m, 4), "3.99"));
            rows.add(usd("GOOGLE WORKSPACE", LocalDate.of(2026, m, 1), "8.40"));
        }

        RecurringReport report = service.detect(6);

        RecurringCharge uber = report.charges().stream().filter(c -> c.key().equals("UBER ONE")).findFirst().orElseThrow();
        assertThat(uber.amount()).isEqualByComparingTo("23.89");
        RecurringCharge google = report.charges().stream().filter(c -> c.key().equals("GOOGLE WORKSPACE")).findFirst()
                .orElseThrow();
        assertThat(google.amountBase()).isEqualByComparingTo("42.00");
        assertThat(google.missing()).isTrue(); // day 1 + 3 days of grace < Dec 10
    }

    @Test
    void ignoresIrregularAmountsInstallmentsAndRareCharges() {
        rows.add(purchase("AMAZON MARKETPLACE", LocalDate.of(2026, 9, 2), "30.00"));
        rows.add(purchase("AMAZON MARKETPLACE", LocalDate.of(2026, 10, 2), "250.00"));
        rows.add(purchase("AMAZON MARKETPLACE", LocalDate.of(2026, 11, 2), "90.00"));
        for (int m = 9; m <= 11; m++) {
            rows.add(Transaction.builder().accountId(1L).date(LocalDate.of(2026, m, 5)).description("LOJA TV")
                    .amount(new BigDecimal("100.00")).currency(CurrencyCode.BRL).kind(TransactionKind.INSTALLMENT)
                    .build());
        }
        rows.add(purchase("CINEMA", LocalDate.of(2026, 10, 9), "40.00"));
        rows.add(purchase("CINEMA", LocalDate.of(2026, 11, 9), "40.00"));

        assertThat(service.detect(6).charges()).isEmpty();
    }

    @Test
    void notYetChargedThisMonthIsNotMissing() {
        for (int m = 8; m <= 11; m++) {
            rows.add(purchase("SPOTIFY", LocalDate.of(2026, m, 8), "21.90"));
        }
        RecurringCharge spotify = service.detect(6).charges().getFirst();
        assertThat(spotify.missing()).isFalse(); // Dec 10 <= day 8 + 3
        assertThat(spotify.priceChange()).isNull();
    }

    @Test
    void rejectsOutOfRangeMonths() {
        assertThatThrownBy(() -> service.detect(2)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.detect(25)).isInstanceOf(BadRequestException.class);
    }

    @ParameterizedTest
    @CsvSource({
        "NETFLIX.COM, NETFLIX",
        "NETFLIX COM, NETFLIX",
        "'UBER *ONE MEMBERSHIP UBER', UBER ONE",
        "SPOTIFY* PREMIUM SUB, SPOTIFY PREMIUM",
        "Conta Telefonia 0012, CONTA TELEFONIA",
        "PÃO DE AÇÚCAR 123, PAO DE ACUCAR",
    })
    void normalizesDescriptions(String raw, String expected) {
        assertThat(RecurringService.normalize(raw)).isEqualTo(expected);
    }

    private static Transaction purchase(String description, LocalDate date, String amount) {
        return Transaction.builder().accountId(1L).date(date).description(description).amount(new BigDecimal(amount))
                .currency(CurrencyCode.BRL).category(Category.SUBSCRIPTIONS).kind(TransactionKind.PURCHASE).build();
    }

    private static Transaction usd(String description, LocalDate date, String amount) {
        return Transaction.builder().accountId(1L).date(date).description(description).amount(new BigDecimal(amount))
                .currency(CurrencyCode.USD).category(Category.SUBSCRIPTIONS).kind(TransactionKind.PURCHASE).build();
    }
}
