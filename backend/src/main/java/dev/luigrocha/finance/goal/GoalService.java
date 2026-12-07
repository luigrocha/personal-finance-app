package dev.luigrocha.finance.goal;

import dev.luigrocha.finance.asset.Asset;
import dev.luigrocha.finance.asset.AssetService;
import dev.luigrocha.finance.asset.Liquidity;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.dashboard.OverviewService;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.SpaceDeleting;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.function.Supplier;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Savings goals of the current space, with progress computed from linked assets or manual contributions. */
@Service
public class GoalService {

    /** Months averaged to get "a normal month" of expenses for EMERGENCY targets. */
    static final int EXPENSE_MONTHS = 3;

    private final SavingsGoalRepository repository;
    private final AssetService assets;
    private final OverviewService overview;
    private final FxConverter fx;
    private final CurrentSpace currentSpace;
    private final CurrentUser currentUser;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public GoalService(SavingsGoalRepository repository, AssetService assets, OverviewService overview,
                       FxConverter fx, CurrentSpace currentSpace, CurrentUser currentUser, Clock clock) {
        this.repository = repository;
        this.assets = assets;
        this.overview = overview;
        this.fx = fx;
        this.currentSpace = currentSpace;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<GoalDto> list() {
        List<SavingsGoal> goals = repository.findBySpaceIdOrderByIdAsc(currentSpace.id());
        Context ctx = new Context(assets.currentSpaceAssets(), memoize(this::monthlyExpenses));
        return goals.stream().map(g -> toDto(g, ctx)).toList();
    }

    @Transactional
    public GoalDto create(GoalRequest r) {
        validateAsset(r.assetId());
        SavingsGoal saved = repository.save(new SavingsGoal(currentSpace.id(), currentUser.id(), r.name().trim(),
                r.kind(), currencyOf(r), targetAmountOf(r), targetMonthsOf(r), r.targetDate(), r.assetId(),
                r.savedAmount(), LocalDate.now(clock)));
        return toDto(saved);
    }

    @Transactional
    public GoalDto update(Long id, GoalRequest r) {
        SavingsGoal goal = require(id);
        validateAsset(r.assetId());
        goal.update(r.name().trim(), r.kind(), currencyOf(r), targetAmountOf(r), targetMonthsOf(r), r.targetDate(),
                r.assetId(), r.savedAmount() == null ? goal.getSavedAmount() : r.savedAmount());
        return toDto(goal);
    }

    @Transactional
    public void delete(Long id) {
        repository.delete(require(id));
    }

    @Transactional
    public GoalDto contribute(Long id, ContributionRequest r) {
        SavingsGoal goal = require(id);
        if (goal.getAssetId() != null) {
            throw new BadRequestException("This goal follows a linked asset; update the asset value instead");
        }
        if (goal.getKind() == GoalKind.EMERGENCY) {
            throw new BadRequestException("EMERGENCY goals without an asset follow your liquid assets");
        }
        if (r.amount().signum() == 0) {
            throw new BadRequestException("'amount' must not be zero");
        }
        goal.contribute(r.amount());
        return toDto(goal);
    }

    private GoalDto toDto(SavingsGoal g) {
        return toDto(g, new Context(assets.currentSpaceAssets(), memoize(this::monthlyExpenses)));
    }

    GoalDto toDto(SavingsGoal g, Context ctx) {
        Asset asset = g.getAssetId() == null ? null
                : ctx.assets().stream().filter(a -> a.getId().equals(g.getAssetId())).findFirst().orElse(null);
        CurrencyCode cur = g.getCurrency();

        BigDecimal monthlyExpenses = null;
        BigDecimal target;
        if (g.getKind() == GoalKind.EMERGENCY) {
            monthlyExpenses = fx.convert(ctx.monthlyExpenses().get(), CurrencyCode.BRL, cur);
            target = monthlyExpenses.multiply(BigDecimal.valueOf(g.getTargetMonths())).setScale(2, RoundingMode.HALF_UP);
        } else {
            target = g.getTargetAmount();
        }

        String source;
        BigDecimal saved;
        if (asset != null) {
            source = "ASSET";
            saved = fx.convert(asset.getValue(), asset.getCurrency(), cur);
        } else if (g.getKind() == GoalKind.EMERGENCY) {
            source = "LIQUID_ASSETS";
            saved = fx.convert(liquid(ctx.assets()), CurrencyCode.BRL, cur);
        } else {
            source = "MANUAL";
            saved = g.getSavedAmount();
        }
        saved = saved.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        BigDecimal remaining = target.subtract(saved).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal progress = target.signum() == 0 ? BigDecimal.ONE.setScale(4)
                : saved.divide(target, 4, RoundingMode.HALF_UP).min(BigDecimal.ONE.setScale(4));

        Integer monthsLeft = null;
        BigDecimal monthlyNeeded = null;
        if (g.getTargetDate() != null) {
            long months = ChronoUnit.MONTHS.between(YearMonth.now(clock), YearMonth.from(g.getTargetDate()));
            monthsLeft = (int) Math.max(1, months);
            monthlyNeeded = remaining.divide(BigDecimal.valueOf(monthsLeft), 2, RoundingMode.UP);
        }

        return new GoalDto(g.getId(), g.getName(), g.getKind(), cur, target, saved, remaining, progress,
                g.getTargetMonths(), g.getTargetDate(), monthsLeft, monthlyNeeded, g.getAssetId(),
                asset == null ? null : asset.getName(), source, monthlyExpenses);
    }

    private BigDecimal liquid(List<Asset> owned) {
        return owned.stream().filter(a -> a.getLiquidity() == Liquidity.HIGH)
                .map(a -> fx.toBase(a.getValue(), a.getCurrency()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Expenses of a normal month in BRL; zero when there is no billed history yet. */
    private BigDecimal monthlyExpenses() {
        try {
            return overview.overview(EXPENSE_MONTHS).normalMonth().expenses();
        } catch (RuntimeException e) {
            return BigDecimal.ZERO.setScale(2);
        }
    }

    private void validateAsset(Long assetId) {
        if (assetId != null) {
            assets.require(assetId);
        }
    }

    private static CurrencyCode currencyOf(GoalRequest r) {
        return r.kind() == GoalKind.EMERGENCY ? CurrencyCode.BRL : r.currency();
    }

    private static BigDecimal targetAmountOf(GoalRequest r) {
        return r.kind() == GoalKind.EMERGENCY ? null : r.targetAmount();
    }

    private static Integer targetMonthsOf(GoalRequest r) {
        return r.kind() == GoalKind.EMERGENCY ? r.targetMonths() : null;
    }

    private SavingsGoal require(Long id) {
        return repository.findByIdAndSpaceId(id, currentSpace.id())
                .orElseThrow(() -> new NotFoundException("Goal", id));
    }

    @EventListener
    @Order(SpaceDeleting.LEAVES)
    @Transactional
    public void onSpaceDeleting(SpaceDeleting event) {
        repository.deleteBySpaceId(event.spaceId());
    }

    private static <T> Supplier<T> memoize(Supplier<T> s) {
        return new Supplier<>() {
            private T value;

            @Override
            public T get() {
                if (value == null) {
                    value = s.get();
                }
                return value;
            }
        };
    }

    record Context(List<Asset> assets, Supplier<BigDecimal> monthlyExpenses) {
    }
}
