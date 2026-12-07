package dev.luigrocha.finance.transaction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.category.CategoryRuleService;
import dev.luigrocha.finance.category.CreateCategoryRuleRequest;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

class TransactionReviewTest {

    private final TransactionRepository repository = mock(TransactionRepository.class);
    private final AccountService accounts = mock(AccountService.class);
    private final CategoryRuleService rules = mock(CategoryRuleService.class);
    private final TransactionService service = new TransactionService(repository, accounts, rules);

    private Transaction market1;
    private Transaction market2;
    private Transaction other;
    private Transaction foreign;

    @BeforeEach
    void setUp() {
        Account own = mock(Account.class);
        when(own.getId()).thenReturn(1L);
        when(accounts.currentSpaceAccounts()).thenReturn(List.of(own));
        market1 = tx(10L, 1L, "MERCADO DEMO", LocalDate.of(2026, 12, 2));
        market2 = tx(11L, 1L, "MERCADO DEMO", LocalDate.of(2026, 12, 4));
        other = tx(12L, 1L, "LOJA TESTE", LocalDate.of(2026, 12, 3));
        foreign = tx(13L, 99L, "ALHEIO", LocalDate.of(2026, 12, 3));
        List<Transaction> all = List.of(market1, market2, other, foreign);
        // Like the real query: only ids that belong to the given (current space's) accounts come back.
        when(repository.findByIdInAndAccountIdIn(anyCollection(), anyCollection())).thenAnswer(inv -> {
            Collection<Long> ids = inv.getArgument(0);
            Collection<Long> accountIds = inv.getArgument(1);
            return all.stream().filter(t -> ids.contains(t.getId()) && accountIds.contains(t.getAccountId())).toList();
        });
    }

    @Test
    void importedPurchasesStartUnreviewedAndAReviewClearsThem() {
        assertThat(market1.isReviewed()).isFalse();
        market1.markReviewed();
        assertThat(market1.isReviewed()).isTrue();
        other.recategorize(Category.CLOTHING);
        assertThat(other.isReviewed()).isTrue();
    }

    @Test
    void confirmsWithoutChangingCategoriesWhenNoneIsGiven() {
        List<TransactionDto> result = service.review(new ReviewRequest(List.of(10L, 12L), null, true));

        assertThat(result).extracting(TransactionDto::id).containsExactly(12L, 10L); // newest first (Dec 3, Dec 2)
        assertThat(result).allMatch(TransactionDto::reviewed);
        assertThat(market1.getCategory()).isEqualTo(Category.OTHER);
        verify(rules, never()).create(any());
    }

    @Test
    void setsCategoryAndLearnsOneRulePerDescription() {
        service.review(new ReviewRequest(List.of(10L, 11L, 10L), Category.GROCERIES, true));

        assertThat(market1.getCategory()).isEqualTo(Category.GROCERIES);
        assertThat(market2.isReviewed()).isTrue();
        ArgumentCaptor<CreateCategoryRuleRequest> rule = ArgumentCaptor.forClass(CreateCategoryRuleRequest.class);
        verify(rules, times(1)).create(rule.capture());
        assertThat(rule.getValue().category()).isEqualTo(Category.GROCERIES);
        assertThat("MERCADO DEMO").matches(rule.getValue().pattern());
    }

    @Test
    void anotherSpacesTransactionIs404AndNothingChanges() {
        assertThatThrownBy(() -> service.review(new ReviewRequest(List.of(10L, 13L), Category.GROCERIES, false)))
                .isInstanceOf(NotFoundException.class);
        assertThat(market1.isReviewed()).isFalse();
    }

    private static Transaction tx(Long id, Long accountId, String description, LocalDate date) {
        Transaction t = Transaction.builder().accountId(accountId).date(date).description(description)
                .amount(new BigDecimal("10.00")).currency(CurrencyCode.BRL).reviewed(false).build();
        ReflectionTestUtils.setField(t, "id", id);
        return t;
    }
}
