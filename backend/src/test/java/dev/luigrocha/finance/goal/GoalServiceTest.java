package dev.luigrocha.finance.goal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.luigrocha.finance.asset.Asset;
import dev.luigrocha.finance.asset.AssetRepository;
import dev.luigrocha.finance.asset.AssetService;
import dev.luigrocha.finance.asset.AssetType;
import dev.luigrocha.finance.asset.Liquidity;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.dashboard.Overview;
import dev.luigrocha.finance.dashboard.OverviewService;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class GoalServiceTest {

    private static final Clock DEC_6_2026 = Clock.fixed(Instant.parse("2026-12-06T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 6);

    private final SavingsGoalRepository repository = mock(SavingsGoalRepository.class);
    private final AssetRepository assetRepository = mock(AssetRepository.class);
    private final OverviewService overview = mock(OverviewService.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final CurrentSpace currentSpace = mock(CurrentSpace.class);
    private Asset cash;
    private Asset usdSavings;

    @BeforeEach
    void setUp() {
        when(currentUser.id()).thenReturn(1L);
        when(currentSpace.id()).thenReturn(1L);
        cash = asset(5L, "Cash", CurrencyCode.BRL, "3000.00", Liquidity.HIGH);
        usdSavings = asset(6L, "USD savings", CurrencyCode.USD, "200.00", Liquidity.MEDIUM);
        when(assetRepository.findBySpaceIdOrderByIdAsc(1L)).thenReturn(List.of(cash, usdSavings));
        when(assetRepository.findByIdAndSpaceId(6L, 1L)).thenReturn(Optional.of(usdSavings));
        Overview ov = mock(Overview.class);
        when(ov.normalMonth()).thenReturn(new Overview.NormalMonth(new BigDecimal("9000"), new BigDecimal("4000"),
                new BigDecimal("2000"), new BigDecimal("6000.00"), new BigDecimal("3000"), new BigDecimal("0.33")));
        when(overview.overview(GoalService.EXPENSE_MONTHS)).thenReturn(ov);
        when(repository.save(any())).thenAnswer(inv -> {
            SavingsGoal g = inv.getArgument(0);
            ReflectionTestUtils.setField(g, "id", 1L);
            return g;
        });
    }

    private GoalService service() {
        return new GoalService(repository, new AssetService(assetRepository, currentSpace, currentUser, DEC_6_2026), overview,
                new FxConverter(new BigDecimal("5.00")), currentSpace, currentUser, DEC_6_2026);
    }

    @Test
    void emergencyTargetIsMonthsOfExpensesAndProgressFollowsLiquidAssets() {
        GoalDto dto = service().create(new GoalRequest("Emergency", GoalKind.EMERGENCY, CurrencyCode.USD, null, 3,
                null, null, null));

        assertThat(dto.currency()).isEqualTo(CurrencyCode.BRL); // forced to base currency
        assertThat(dto.monthlyExpenses()).isEqualByComparingTo("6000.00");
        assertThat(dto.target()).isEqualByComparingTo("18000.00");
        assertThat(dto.saved()).isEqualByComparingTo("3000.00"); // only HIGH liquidity
        assertThat(dto.savedSource()).isEqualTo("LIQUID_ASSETS");
        assertThat(dto.progress()).isEqualByComparingTo("0.1667");
        assertThat(dto.remaining()).isEqualByComparingTo("15000.00");
        assertThat(dto.monthsLeft()).isNull();
    }

    @Test
    void savingsGoalWithDateSuggestsMonthlyContribution() {
        GoalDto dto = service().create(new GoalRequest("Trip", GoalKind.SAVINGS, CurrencyCode.USD,
                new BigDecimal("1000.00"), null, LocalDate.of(2027, 4, 1), null, new BigDecimal("400.00")));

        assertThat(dto.savedSource()).isEqualTo("MANUAL");
        assertThat(dto.remaining()).isEqualByComparingTo("600.00");
        assertThat(dto.monthsLeft()).isEqualTo(4); // Dec -> Apr
        assertThat(dto.monthlyNeeded()).isEqualByComparingTo("150.00");
        assertThat(dto.progress()).isEqualByComparingTo("0.4");
    }

    @Test
    void linkedAssetIsConvertedToGoalCurrency() {
        GoalDto dto = service().create(new GoalRequest("Laptop", GoalKind.SAVINGS, CurrencyCode.BRL,
                new BigDecimal("4000.00"), null, null, 6L, new BigDecimal("999.00")));

        assertThat(dto.savedSource()).isEqualTo("ASSET");
        assertThat(dto.assetName()).isEqualTo("USD savings");
        assertThat(dto.saved()).isEqualByComparingTo("1000.00"); // 200 USD * 5
        assertThat(dto.progress()).isEqualByComparingTo("0.25");
    }

    @Test
    void progressIsCappedAtOne() {
        GoalDto dto = service().create(new GoalRequest("Small", GoalKind.SAVINGS, CurrencyCode.BRL,
                new BigDecimal("100.00"), null, null, null, new BigDecimal("250.00")));

        assertThat(dto.progress()).isEqualByComparingTo("1");
        assertThat(dto.remaining()).isEqualByComparingTo("0");
    }

    @Test
    void contributionAddsToManualGoalAndNeverGoesNegative() {
        SavingsGoal goal = new SavingsGoal(1L, 1L, "Trip", GoalKind.SAVINGS, CurrencyCode.BRL, new BigDecimal("1000"),
                null, null, null, new BigDecimal("100.00"), TODAY);
        ReflectionTestUtils.setField(goal, "id", 7L);
        when(repository.findByIdAndSpaceId(7L, 1L)).thenReturn(Optional.of(goal));

        assertThat(service().contribute(7L, new ContributionRequest(new BigDecimal("50.00"))).saved())
                .isEqualByComparingTo("150.00");
        assertThat(service().contribute(7L, new ContributionRequest(new BigDecimal("-500.00"))).saved())
                .isEqualByComparingTo("0.00");
    }

    @Test
    void contributionIsRejectedForLinkedOrEmergencyGoals() {
        SavingsGoal linked = new SavingsGoal(1L, 1L, "L", GoalKind.SAVINGS, CurrencyCode.BRL, BigDecimal.TEN, null, null,
                6L, null, TODAY);
        SavingsGoal emergency = new SavingsGoal(1L, 1L, "E", GoalKind.EMERGENCY, CurrencyCode.BRL, null, 3, null, null,
                null, TODAY);
        when(repository.findByIdAndSpaceId(8L, 1L)).thenReturn(Optional.of(linked));
        when(repository.findByIdAndSpaceId(9L, 1L)).thenReturn(Optional.of(emergency));

        assertThatThrownBy(() -> service().contribute(8L, new ContributionRequest(BigDecimal.ONE)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service().contribute(9L, new ContributionRequest(BigDecimal.ONE)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void emergencyWithoutHistoryHasZeroTarget() {
        when(overview.overview(GoalService.EXPENSE_MONTHS)).thenThrow(new IllegalStateException("no statements"));

        GoalDto dto = service().create(new GoalRequest("E", GoalKind.EMERGENCY, CurrencyCode.BRL, null, 6, null,
                null, null));

        assertThat(dto.target()).isEqualByComparingTo("0");
        assertThat(dto.progress()).isEqualByComparingTo("1");
    }

    @Test
    void unknownAssetOrGoalIs404() {
        assertThatThrownBy(() -> service().create(new GoalRequest("X", GoalKind.SAVINGS, CurrencyCode.BRL,
                BigDecimal.TEN, null, null, 99L, null))).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service().delete(42L)).isInstanceOf(NotFoundException.class);
    }

    private static Asset asset(Long id, String name, CurrencyCode currency, String value, Liquidity liquidity) {
        Asset a = new Asset(1L, 1L, name, AssetType.CASH, currency, new BigDecimal(value), liquidity, TODAY);
        ReflectionTestUtils.setField(a, "id", id);
        return a;
    }
}
