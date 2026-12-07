package dev.luigrocha.finance.recurring;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.budget.BudgetQueries;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.recurring.RecurringCharge.MonthAmount;
import dev.luigrocha.finance.transaction.Transaction;
import dev.luigrocha.finance.transaction.TransactionKind;
import dev.luigrocha.finance.transaction.TransactionQueries;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.SpaceDeleting;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.time.Clock;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Finds charges that repeat month after month with a similar amount, from the card transactions of the last
 * N months (by purchase date). Installments are left out: they are not subscriptions.
 */
@Service
public class RecurringService {

    static final int MIN_MONTHS_SEEN = 3;
    /** Max spread of the monthly amounts (before the latest month) around their median: 15%. */
    static final BigDecimal MAX_SPREAD = new BigDecimal("0.15");
    static final BigDecimal PRICE_CHANGE_THRESHOLD = new BigDecimal("0.05");
    static final int GRACE_DAYS = 3;

    private static final Pattern NOT_LETTERS = Pattern.compile("[^A-Z ]");
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Set<String> NOISE = Set.of("COM", "BR", "WWW", "LTDA", "SA", "PAG", "PGT", "DEB", "AUT",
            "PENDING", "MEMBERSHIP", "SUBSCRIPTION", "SUB");

    private final TransactionQueries transactions;
    private final AccountService accounts;
    private final RecurringDecisionRepository decisions;
    private final BudgetQueries budgets;
    private final CurrentSpace currentSpace;
    private final CurrentUser currentUser;
    private final FxConverter fx;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public RecurringService(TransactionQueries transactions, AccountService accounts,
                            RecurringDecisionRepository decisions, BudgetQueries budgets, CurrentSpace currentSpace,
                            CurrentUser currentUser, FxConverter fx, Clock clock) {
        this.transactions = transactions;
        this.accounts = accounts;
        this.decisions = decisions;
        this.budgets = budgets;
        this.currentSpace = currentSpace;
        this.currentUser = currentUser;
        this.fx = fx;
        this.clock = clock;
    }

    /** Stores (or replaces) what the user decided for one recurring charge. */
    @Transactional
    public DecisionDto decide(DecisionRequest r) {
        Long spaceId = currentSpace.id();
        String key = r.key().trim().toUpperCase(Locale.ROOT);
        RecurringDecision d = decisions.findBySpaceIdAndChargeKeyAndCurrency(spaceId, key, r.currency())
                .orElseGet(() -> new RecurringDecision(spaceId, currentUser.id(), key, r.currency()));
        d.decide(r.decision(), r.newAmount(), r.note() == null || r.note().isBlank() ? null : r.note().trim(),
                java.time.LocalDate.now(clock));
        return DecisionDto.from(decisions.save(d));
    }

    /** Removes the decision (back to "not decided"); missing decisions are ignored. */
    @Transactional
    public void undecide(String key, CurrencyCode currency) {
        decisions.findBySpaceIdAndChargeKeyAndCurrency(currentSpace.id(), key.trim().toUpperCase(Locale.ROOT),
                        currency)
                .ifPresent(decisions::delete);
    }

    @Transactional(readOnly = true)
    public RecurringReport detect(int months) {
        if (months < MIN_MONTHS_SEEN || months > 24) {
            throw new BadRequestException("'months' must be between " + MIN_MONTHS_SEEN + " and 24");
        }
        YearMonth to = YearMonth.now(clock);
        YearMonth from = to.minusMonths(months - 1L);
        List<Long> own = accounts.currentSpaceAccounts().stream().map(Account::getId).toList();
        List<Transaction> rows = own.isEmpty() ? List.of()
                : transactions.between(own, from.atDay(1), to.atEndOfMonth(),
                        TransactionKind.PAYMENT);

        Map<String, List<Transaction>> byKey = rows.stream()
                .filter(t -> t.getKind() == TransactionKind.PURCHASE || t.getKind() == TransactionKind.REFUND)
                .collect(Collectors.groupingBy(t -> normalize(t.getDescription()) + "|" + t.getCurrency()));

        Map<String, RecurringDecision> decided = decisions.findBySpaceId(currentSpace.id()).stream()
                .collect(Collectors.toMap(d -> d.getChargeKey() + "|" + d.getCurrency(), d -> d, (a, b) -> a));
        List<RecurringCharge> charges = new ArrayList<>();
        java.time.LocalDate today = java.time.LocalDate.now(clock);
        byKey.forEach((key, txs) -> toCharge(key.substring(0, key.indexOf('|')), txs, today, decided.get(key))
                .ifPresent(charges::add));
        charges.sort(Comparator.comparing(RecurringCharge::missing)
                .thenComparing(RecurringCharge::amountBase, Comparator.reverseOrder()));

        List<RecurringCharge> active = charges.stream().filter(c -> !c.missing()).toList();
        BigDecimal monthly = active.stream().map(RecurringCharge::amountBase).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        int increases = (int) active.stream()
                .filter(c -> c.priceChange() != null && c.priceChange().signum() > 0).count();
        BigDecimal planned = active.stream().map(RecurringCharge::plannedBase).reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal limit = budgets.forCategory(currentSpace.id(), Category.SUBSCRIPTIONS)
                .map(b -> fx.toBase(b.getMonthlyLimit(), b.getCurrency())).orElse(null);
        return new RecurringReport(from, to, CurrencyCode.BRL, fx.usdRate(), monthly,
                monthly.multiply(BigDecimal.valueOf(12)), increases, planned, monthly.subtract(planned), limit,
                charges);
    }

    @EventListener
    @Order(SpaceDeleting.LEAVES)
    @Transactional
    public void onSpaceDeleting(SpaceDeleting event) {
        decisions.deleteBySpaceId(event.spaceId());
    }

    private java.util.Optional<RecurringCharge> toCharge(String key, List<Transaction> txs, java.time.LocalDate today,
                                                         RecurringDecision decision) {
        if (key.isBlank()) {
            return java.util.Optional.empty();
        }
        TreeMap<YearMonth, BigDecimal> perMonth = new TreeMap<>();
        for (Transaction t : txs) {
            BigDecimal signed = t.getKind() == TransactionKind.REFUND ? t.getAmount().negate() : t.getAmount();
            perMonth.merge(YearMonth.from(t.getDate()), signed, BigDecimal::add);
        }
        perMonth.values().removeIf(v -> v.signum() <= 0);
        if (perMonth.size() < MIN_MONTHS_SEEN) {
            return java.util.Optional.empty();
        }
        YearMonth lastMonth = perMonth.lastKey();
        BigDecimal amount = perMonth.lastEntry().getValue();
        // Stability is judged on the months before the latest one, so a price increase is still detected.
        List<BigDecimal> before = new ArrayList<>(perMonth.headMap(lastMonth).values());
        if (!isStable(before)) {
            return java.util.Optional.empty();
        }
        BigDecimal previous = before.getLast();
        BigDecimal change = amount.subtract(previous).divide(previous, 4, RoundingMode.HALF_UP);
        BigDecimal priceChange = change.abs().compareTo(PRICE_CHANGE_THRESHOLD) >= 0 ? change : null;

        Transaction latest = txs.stream().max(Comparator.comparing(Transaction::getDate)).orElseThrow();
        BigDecimal base = fx.toBase(amount, latest.getCurrency());
        List<MonthAmount> history = perMonth.entrySet().stream()
                .map(e -> new MonthAmount(e.getKey(), e.getValue().setScale(2, RoundingMode.HALF_UP))).toList();
        boolean missing = isMissing(latest.getDate(), today);
        Decision decided = decision == null ? null : decision.getDecision();
        BigDecimal planned = switch (decided) {
            case null -> base;
            case KEEP -> base;
            case CANCEL -> BigDecimal.ZERO.setScale(2);
            case DOWNGRADE -> fx.toBase(decision.getNewAmount(), latest.getCurrency());
        };
        String hint = null;
        if (decided == Decision.CANCEL && !missing && !latest.getDate().isBefore(decision.getDecidedOn())) {
            hint = "CANCEL_PENDING";
        } else if (missing) {
            hint = "STOPPED";
        } else if (priceChange != null && priceChange.signum() > 0 && decided == null) {
            hint = "PRICE_UP";
        }
        return java.util.Optional.of(new RecurringCharge(key, latest.getDescription().trim(), latest.getCategory(),
                latest.getCurrency(), perMonth.size(), latest.getDate(), amount.setScale(2, RoundingMode.HALF_UP),
                previous.setScale(2, RoundingMode.HALF_UP), priceChange, missing, base,
                base.multiply(BigDecimal.valueOf(12)), history, decision == null ? null : DecisionDto.from(decision),
                hint, planned));
    }

    /**
     * Missing = it did not show up when expected: nothing last month or this month, or this month is already
     * {@link #GRACE_DAYS} days past the day it used to be charged.
     */
    static boolean isMissing(java.time.LocalDate last, java.time.LocalDate today) {
        YearMonth lastMonth = YearMonth.from(last);
        YearMonth current = YearMonth.from(today);
        if (!lastMonth.isBefore(current)) {
            return false;
        }
        return lastMonth.isBefore(current.minusMonths(1)) || today.getDayOfMonth() > last.getDayOfMonth() + GRACE_DAYS;
    }

    /** True when every amount is within {@link #MAX_SPREAD} of the median (a single value is stable). */
    static boolean isStable(List<BigDecimal> amounts) {
        if (amounts.isEmpty()) {
            return false;
        }
        List<BigDecimal> sorted = amounts.stream().sorted().toList();
        BigDecimal median = sorted.get(sorted.size() / 2);
        BigDecimal allowed = median.multiply(MAX_SPREAD);
        return sorted.stream().allMatch(a -> a.subtract(median).abs().compareTo(allowed) <= 0);
    }

    /** "NETFLIX.COM" and "NETFLIX COM" → "NETFLIX"; "UBER *ONE MEMBERSHIP" → "UBER ONE". */
    static String normalize(String description) {
        String ascii = Normalizer.normalize(description, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toUpperCase(Locale.ROOT).replace('.', ' ').replace('*', ' ');
        String letters = SPACES.matcher(NOT_LETTERS.matcher(ascii).replaceAll(" ")).replaceAll(" ").trim();
        return java.util.Arrays.stream(letters.split(" "))
                .filter(w -> w.length() > 1 && !NOISE.contains(w))
                .distinct()
                .limit(3)
                .collect(Collectors.joining(" "));
    }
}
