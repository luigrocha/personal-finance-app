package dev.luigrocha.finance.demo;

import dev.luigrocha.finance.account.Account;
import dev.luigrocha.finance.account.AccountOwner;
import dev.luigrocha.finance.account.AccountRepository;
import dev.luigrocha.finance.account.AccountType;
import dev.luigrocha.finance.account.Institution;
import dev.luigrocha.finance.asset.Asset;
import dev.luigrocha.finance.asset.AssetRepository;
import dev.luigrocha.finance.asset.AssetType;
import dev.luigrocha.finance.asset.Liquidity;
import dev.luigrocha.finance.category.CategorizationService;
import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.config.AppProperties;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.goal.GoalKind;
import dev.luigrocha.finance.goal.SavingsGoal;
import dev.luigrocha.finance.goal.SavingsGoalRepository;
import dev.luigrocha.finance.trip.Trip;
import dev.luigrocha.finance.trip.TripExpense;
import dev.luigrocha.finance.trip.TripExpenseRepository;
import dev.luigrocha.finance.trip.TripRepository;
import dev.luigrocha.finance.payment.PaymentRecord;
import dev.luigrocha.finance.payment.PaymentRecordRepository;
import dev.luigrocha.finance.schedule.PaymentType;
import dev.luigrocha.finance.schedule.ScheduledPayment;
import dev.luigrocha.finance.schedule.ScheduledPaymentRepository;
import dev.luigrocha.finance.space.SpaceService;
import dev.luigrocha.finance.statement.Statement;
import dev.luigrocha.finance.statement.StatementRepository;
import dev.luigrocha.finance.transaction.Transaction;
import dev.luigrocha.finance.transaction.TransactionKind;
import dev.luigrocha.finance.transaction.TransactionRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads SYNTHETIC demo data relative to today (three full months plus the current month to date) (profile {@code demo}, included in {@code dev}).
 * Seeds the demo user's personal space and runs only when it has no accounts, so restarts against a persistent DB are idempotent.
 * Every name, merchant and amount here is invented.
 */
@Component
@Profile("demo")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    /** Number of calendar months seeded, including the current (partial) one. */
    private static final int MONTHS = 4;

    private final AccountRepository accounts;
    private final ScheduledPaymentRepository scheduled;
    private final StatementRepository statements;
    private final TransactionRepository transactions;
    private final AssetRepository assets;
    private final PaymentRecordRepository paymentRecords;
    private final SavingsGoalRepository goals;
    private final TripRepository trips;
    private final TripExpenseRepository tripExpenses;
    private final CategorizationService categorization;
    private final SpaceService spaces;
    private final AppProperties props;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public DemoDataSeeder(AccountRepository accounts, ScheduledPaymentRepository scheduled,
                          StatementRepository statements, TransactionRepository transactions,
                          AssetRepository assets, PaymentRecordRepository paymentRecords,
                          SavingsGoalRepository goals, TripRepository trips, TripExpenseRepository tripExpenses,
                          CategorizationService categorization, SpaceService spaces, AppProperties props,
                          Clock clock) {
        this.accounts = accounts;
        this.scheduled = scheduled;
        this.statements = statements;
        this.transactions = transactions;
        this.assets = assets;
        this.paymentRecords = paymentRecords;
        this.goals = goals;
        this.trips = trips;
        this.tripExpenses = tripExpenses;
        this.categorization = categorization;
        this.spaces = spaces;
        this.props = props;
        this.clock = clock;
    }

    /** Where the demo rows go and who "created" them. */
    private record Ids(Long space, Long user) {
    }

    /** A recurring purchase template: day of month, merchant, amount, card. */
    private record Spend(int day, String description, String amount, int card) {
    }

    /** An installment plan started {@code startOffset} months before the current month. */
    private record Plan(int day, String description, String amount, int installments, int startOffset, int card) {
    }

    private static final int SANTANDER = 0;
    private static final int NUBANK = 1;
    private static final int DINERS = 2;

    private static final List<Spend> MONTHLY = List.of(
            new Spend(2, "SUPERMERCADO ZONA NORTE", "386.40", SANTANDER),
            new Spend(3, "UBER *TRIP", "27.90", SANTANDER),
            new Spend(5, "IFOOD *RESTAURANTE DEMO", "74.50", SANTANDER),
            new Spend(9, "HORTIFRUTI CENTRO", "112.35", NUBANK),
            new Spend(11, "DROGASIL 0001", "64.80", SANTANDER),
            new Spend(12, "AMAZON MARKETPLACE", "149.90", SANTANDER),
            new Spend(13, "UBER *TRIP", "33.10", NUBANK),
            new Spend(15, "BAR DO EXEMPLO", "182.00", SANTANDER),
            new Spend(16, "VIVO FIBRA", "129.99", SANTANDER),
            new Spend(17, "SUPERMAXI DEMO", "58.20", DINERS),
            new Spend(18, "SHOPEE *LOJA TESTE", "89.70", NUBANK),
            new Spend(20, "PAO DE ACUCAR 123", "243.15", SANTANDER),
            new Spend(21, "99APP *CORRIDA", "18.40", SANTANDER),
            new Spend(22, "RESTAURANTE SABOR FICTICIO", "136.00", NUBANK),
            new Spend(24, "RENNER LOJA 10", "159.90", SANTANDER),
            new Spend(25, "IFOOD *PIZZARIA MODELO", "92.30", NUBANK),
            new Spend(26, "LIGHT SERVICOS DE ELETRICIDADE", "214.37", SANTANDER),
            new Spend(27, "SACOLAO DAS FRUTAS", "71.60", SANTANDER),
            new Spend(28, "UDEMY ONLINE COURSE", "12.99", DINERS));

    /**
     * Subscriptions with a fixed price, so the recurring-charge detector has something to find: the streaming
     * price goes up this month (charged on day 1) and the cloud storage was cancelled last month.
     */
    private record Subscription(int day, String description, String amount, String currentAmount, int card,
                                boolean cancelledLastMonth) {
    }

    private static final List<Subscription> SUBSCRIPTIONS = List.of(
            new Subscription(1, "NETFLIX.COM", "39.90", "44.90", SANTANDER, false),
            new Subscription(8, "SPOTIFY", "21.90", "21.90", NUBANK, false),
            new Subscription(1, "SMART FIT DEMO", "119.90", "119.90", SANTANDER, false),
            new Subscription(1, "ICLOUD DEMO", "9.90", "9.90", SANTANDER, true));

    private static final List<Plan> PLANS = List.of(
            new Plan(10, "MAGAZINE EXEMPLO TV 50", "249.90", 10, 4, SANTANDER),
            new Plan(14, "AMAZON MARKETPLACE", "129.90", 6, 1, SANTANDER),
            new Plan(4, "LATAM AIRLINES", "412.33", 5, 0, SANTANDER),
            new Plan(19, "ZARA ONLINE", "99.98", 3, 2, NUBANK),
            new Plan(7, "AMAZON.COM", "62.16", 12, 5, DINERS));

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Long userId = props.demoUserId();
        Long spaceId = spaces.personalSpaceOf(userId);
        Ids ids = new Ids(spaceId, userId);
        if (!accounts.findBySpaceIdOrderByIdAsc(spaceId).isEmpty()) {
            log.info("Demo data already present, skipping");
            return;
        }
        List<Account> cards = accounts.saveAll(List.of(
                new Account(ids.space(), ids.user(), "Santander Unique", AccountType.CREDIT_CARD, Institution.SANTANDER,
                        CurrencyCode.BRL, AccountOwner.SELF),
                new Account(ids.space(), ids.user(), "Nubank (partner)", AccountType.CREDIT_CARD, Institution.NUBANK,
                        CurrencyCode.BRL, AccountOwner.PARTNER),
                new Account(ids.space(), ids.user(), "Diners Ecuador", AccountType.CREDIT_CARD, Institution.DINERS_EC,
                        CurrencyCode.USD, AccountOwner.SELF)));

        List<ScheduledPayment> payments = seedScheduledPayments(ids, cards);

        LocalDate today = LocalDate.now(clock);
        seedAssets(ids, today);
        seedGoals(ids, today);
        seedTrip(ids, today);
        seedPaymentRecords(ids, payments, today);
        YearMonth current = YearMonth.from(today);
        int[] dueDays = {7, 20, 4};
        for (int offset = MONTHS - 1; offset >= 0; offset--) {
            YearMonth month = current.minusMonths(offset);
            for (int card = 0; card < cards.size(); card++) {
                Account account = cards.get(card);
                List<Transaction.Builder> lines = linesFor(spaceId, card, month, offset, today, account);
                if (lines.isEmpty()) {
                    continue;
                }
                BigDecimal total = lines.stream().map(b -> b.build().getAmount())
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                Statement statement = statements.save(new Statement(account.getId(), account.getInstitution(),
                        month.plusMonths(1).atDay(dueDays[card]), month.atEndOfMonth(), total, BigDecimal.ZERO,
                        account.getCurrency(), true, lines.size(), List.of("Synthetic demo statement"),
                        clock.instant()));
                // The current month's purchases start in the "Por revisar" inbox, like a fresh import.
                boolean currentMonth = offset == 0;
                transactions.saveAll(lines.stream()
                        .map(b -> b.statementId(statement.getId())
                                .reviewed(!currentMonth || b.build().getKind() == TransactionKind.PAYMENT)
                                .build())
                        .toList());
            }
        }
        log.info("Seeded synthetic demo data for {} months", MONTHS);
    }

    private List<Transaction.Builder> linesFor(Long spaceId, int card, YearMonth month, int offset, LocalDate today,
                                               Account account) {
        List<Transaction.Builder> lines = new ArrayList<>();
        // Small month-to-month variation so charts are not flat.
        BigDecimal factor = BigDecimal.ONE.add(BigDecimal.valueOf(offset * 7L, 2));
        for (Spend s : MONTHLY) {
            LocalDate date = month.atDay(Math.min(s.day(), month.lengthOfMonth()));
            if (s.card() != card || date.isAfter(today)) {
                continue;
            }
            BigDecimal amount = new BigDecimal(s.amount()).multiply(factor).setScale(2, RoundingMode.HALF_UP);
            lines.add(base(account, date, s.description(), amount).kind(TransactionKind.PURCHASE)
                    .category(categorization.categorize(spaceId, s.description())));
        }
        for (Subscription sub : SUBSCRIPTIONS) {
            LocalDate date = month.atDay(Math.min(sub.day(), month.lengthOfMonth()));
            if (sub.card() != card || date.isAfter(today) || (offset <= 1 && sub.cancelledLastMonth())) {
                continue;
            }
            String amount = offset == 0 ? sub.currentAmount() : sub.amount();
            lines.add(base(account, date, sub.description(), new BigDecimal(amount)).kind(TransactionKind.PURCHASE)
                    .category(categorization.categorize(spaceId, sub.description())));
        }
        for (Plan p : PLANS) {
            int number = p.startOffset() - offset + 1;
            LocalDate date = month.atDay(Math.min(p.day(), month.lengthOfMonth()));
            if (p.card() != card || number < 1 || number > p.installments() || date.isAfter(today)) {
                continue;
            }
            lines.add(base(account, date, p.description(), new BigDecimal(p.amount()))
                    .kind(number == 1 ? TransactionKind.NEW_INSTALLMENT_PURCHASE : TransactionKind.INSTALLMENT)
                    .installment(number, p.installments())
                    .category(categorization.categorize(spaceId, p.description())));
        }
        if (card == SANTANDER && month.atDay(1).isBefore(today)) {
            lines.add(base(account, month.atDay(1), "IOF COMPRA INTERNACIONAL", new BigDecimal("4.87"))
                    .kind(TransactionKind.FEE).category(Category.FEES_INTEREST));
        }
        return lines;
    }

    private static Transaction.Builder base(Account account, LocalDate date, String description, BigDecimal amount) {
        return Transaction.builder().accountId(account.getId()).date(date).description(description)
                .amount(amount).currency(account.getCurrency());
    }

    /** Synthetic assets and one card debt (negative value) so the overview shows net worth. */
    private void seedAssets(Ids ids, LocalDate today) {
        assets.saveAll(List.of(
                new Asset(ids.space(), ids.user(), "Emergency fund (CDB)", AssetType.CASH, CurrencyCode.BRL,
                        new BigDecimal("21000.00"), Liquidity.HIGH, today),
                new Asset(ids.space(), ids.user(), "Savings account (demo)", AssetType.SAVINGS, CurrencyCode.BRL,
                        new BigDecimal("8500.00"), Liquidity.MEDIUM, today),
                new Asset(ids.space(), ids.user(), "Retirement plan (demo)", AssetType.RETIREMENT, CurrencyCode.USD,
                        new BigDecimal("9000.00"), Liquidity.LOW, today),
                new Asset(ids.space(), ids.user(), "Index fund portfolio (demo)", AssetType.INVESTMENT, CurrencyCode.USD,
                        new BigDecimal("12000.00"), Liquidity.MEDIUM, today),
                new Asset(ids.space(), ids.user(), "Card balance carried (demo)", AssetType.DEBT, CurrencyCode.BRL,
                        new BigDecimal("-3200.00"), Liquidity.DEBT, today)));
    }

    /** A synthetic trip that started 5 days ago, with a few expenses (gifts already over pace). */
    private void seedTrip(Ids ids, LocalDate today) {
        Trip trip = new Trip(ids.space(), ids.user(), "Beach holidays (demo)", today.minusDays(5), today.plusDays(10), CurrencyCode.USD);
        trip.addLine("Food and outings", new BigDecimal("600.00"));
        trip.addLine("Transport", new BigDecimal("200.00"));
        trip.addLine("Gifts", new BigDecimal("150.00"));
        trip.addLine("Unexpected", new BigDecimal("100.00"));
        trips.saveAndFlush(trip);
        Long food = trip.getLines().get(0).getId();
        Long transport = trip.getLines().get(1).getId();
        Long gifts = trip.getLines().get(2).getId();
        tripExpenses.saveAll(List.of(
                new TripExpense(trip.getId(), food, today.minusDays(5), "Dinner (demo)", new BigDecimal("48.00")),
                new TripExpense(trip.getId(), food, today.minusDays(3), "Market (demo)", new BigDecimal("62.50")),
                new TripExpense(trip.getId(), transport, today.minusDays(4), "Bus ticket (demo)",
                        new BigDecimal("35.00")),
                new TripExpense(trip.getId(), gifts, today.minusDays(1), "Souvenirs (demo)",
                        new BigDecimal("95.00"))));
    }

    /** Three synthetic goals: an emergency fund on liquid assets, a trip (manual) and a laptop (dated). */
    private void seedGoals(Ids ids, LocalDate today) {
        goals.saveAll(List.of(
                new SavingsGoal(ids.space(), ids.user(), "Emergency fund", GoalKind.EMERGENCY, CurrencyCode.BRL, null, 3, null, null,
                        null, today),
                new SavingsGoal(ids.space(), ids.user(), "Trip to the beach (demo)", GoalKind.SAVINGS, CurrencyCode.USD,
                        new BigDecimal("1500.00"), null, today.plusMonths(4).withDayOfMonth(1), null,
                        new BigDecimal("450.00"), today),
                new SavingsGoal(ids.space(), ids.user(), "New laptop (demo)", GoalKind.SAVINGS, CurrencyCode.BRL,
                        new BigDecimal("7000.00"), null, today.plusMonths(8).withDayOfMonth(1), null,
                        new BigDecimal("1200.00"), today)));
    }

    /**
     * Marks two synthetic scheduled payments (rent and the freelance income) as paid this month. No asset is
     * linked, so the seeded asset values stay as they are.
     */
    private void seedPaymentRecords(Ids ids, List<ScheduledPayment> payments, LocalDate today) {
        YearMonth month = YearMonth.from(today);
        paymentRecords.saveAll(payments.stream()
                .filter(p -> p.getName().equals("Aluguel") || p.getName().equals("Freelance"))
                .map(p -> new PaymentRecord(ids.space(), ids.user(), p.getId(), month,
                        month.atDay(Math.min(p.getDayOfMonth(), today.getDayOfMonth())), p.getAmount(),
                        p.getCurrency(), null, null, "Synthetic demo record"))
                .toList());
    }

    private List<ScheduledPayment> seedScheduledPayments(Ids ids, List<Account> cards) {
        return scheduled.saveAll(List.of(
                new ScheduledPayment(ids.space(), ids.user(), "Salario", 30, new BigDecimal("8700.00"), CurrencyCode.BRL, null,
                        PaymentType.INCOME),
                new ScheduledPayment(ids.space(), ids.user(), "Freelance", 2, new BigDecimal("700.00"), CurrencyCode.USD, null,
                        PaymentType.INCOME),
                new ScheduledPayment(ids.space(), ids.user(), "Aluguel", 7, new BigDecimal("2300.00"), CurrencyCode.BRL, null,
                        PaymentType.RENT),
                new ScheduledPayment(ids.space(), ids.user(), "Condominio", 10, new BigDecimal("720.00"), CurrencyCode.BRL, null,
                        PaymentType.OTHER),
                new ScheduledPayment(ids.space(), ids.user(), "Tarjeta Santander", 7, new BigDecimal("3200.00"), CurrencyCode.BRL,
                        cards.get(SANTANDER).getId(), PaymentType.CARD_BILL),
                new ScheduledPayment(ids.space(), ids.user(), "Tarjeta Nubank", 20, new BigDecimal("950.00"), CurrencyCode.BRL,
                        cards.get(NUBANK).getId(), PaymentType.CARD_BILL),
                new ScheduledPayment(ids.space(), ids.user(), "Luz y gas", 14, new BigDecimal("260.00"), CurrencyCode.BRL, null,
                        PaymentType.UTILITY)));
    }
}
