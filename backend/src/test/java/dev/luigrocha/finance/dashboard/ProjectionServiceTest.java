package dev.luigrocha.finance.dashboard;

import dev.luigrocha.finance.payment.PaymentRecordQueries;
import dev.luigrocha.finance.schedule.ScheduledPaymentQueries;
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
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.payment.PaymentRecord;
import dev.luigrocha.finance.payment.PaymentRecordRepository;
import dev.luigrocha.finance.schedule.PaymentType;
import dev.luigrocha.finance.schedule.ScheduledPayment;
import dev.luigrocha.finance.schedule.ScheduledPaymentRepository;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class ProjectionServiceTest {

    private static final Clock DEC_6_2026 = Clock.fixed(Instant.parse("2026-12-06T12:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 6);

    private final ScheduledPaymentRepository schedule = mock(ScheduledPaymentRepository.class);
    private final PaymentRecordRepository records = mock(PaymentRecordRepository.class);
    private final AssetRepository assetRepository = mock(AssetRepository.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final CurrentSpace currentSpace = mock(CurrentSpace.class);

    private ScheduledPayment rent;
    private ScheduledPayment salary;
    private ScheduledPayment phone;
    private ScheduledPayment usdIncome;

    @BeforeEach
    void setUp() {
        when(currentUser.id()).thenReturn(1L);
        when(currentSpace.id()).thenReturn(1L);
        when(currentSpace.allows(any(), any())).thenReturn(true);
        rent = payment(1L, "Rent", 5, "2000.00", CurrencyCode.BRL, PaymentType.RENT);
        phone = payment(2L, "Phone", 3, "100.00", CurrencyCode.BRL, PaymentType.UTILITY);
        salary = payment(3L, "Salary", 31, "5000.00", CurrencyCode.BRL, PaymentType.INCOME);
        usdIncome = payment(4L, "Freelance", 10, "100.00", CurrencyCode.USD, PaymentType.INCOME);
        when(schedule.findBySpaceIdOrderByDayOfMonthAscIdAsc(1L)).thenReturn(List.of(phone, rent, usdIncome, salary));
        when(assetRepository.findBySpaceIdOrderByIdAsc(1L)).thenReturn(List.of(
                new Asset(1L, 1L, "Cash", AssetType.CASH, CurrencyCode.BRL, new BigDecimal("1000.00"), Liquidity.HIGH, TODAY),
                new Asset(1L, 1L, "Pension", AssetType.RETIREMENT, CurrencyCode.BRL, new BigDecimal("9999.00"),
                        Liquidity.LOW, TODAY)));
        // Rent was already paid this month: the cash balance already reflects it.
        when(records.findBySpaceIdAndPeriodOrderByPaidOnAscIdAsc(1L, "2026-12")).thenReturn(List.of(
                new PaymentRecord(1L, 1L, 1L, YearMonth.of(2026, 12), TODAY, new BigDecimal("2000.00"), CurrencyCode.BRL,
                        null, null, null)));
    }

    private ProjectionService service() {
        return new ProjectionService(new ScheduledPaymentQueries(schedule), new PaymentRecordQueries(records), new AssetService(assetRepository, currentSpace, currentUser, DEC_6_2026),
                new FxConverter(new BigDecimal("5.00")), currentSpace, DEC_6_2026);
    }

    @Test
    void startsFromLiquidAssetsOnly() {
        Projection p = service().project(30);

        assertThat(p.start()).isEqualTo(TODAY);
        assertThat(p.startBalance()).isEqualByComparingTo("1000.00");
        assertThat(p.points()).hasSize(30);
        assertThat(p.points().getFirst().date()).isEqualTo(TODAY);
        assertThat(p.points().getLast().date()).isEqualTo(TODAY.plusDays(29));
    }

    @Test
    void overdueUnpaidPaymentIsCountedTodayAndPaidOneIsSkipped() {
        Projection p = service().project(30);

        // Phone (day 3) is unpaid -> today, overdue. Rent (day 5) is paid -> not in December.
        assertThat(p.events().getFirst().name()).isEqualTo("Phone");
        assertThat(p.events().getFirst().date()).isEqualTo(TODAY);
        assertThat(p.events().getFirst().overdue()).isTrue();
        assertThat(p.events()).noneMatch(e -> e.name().equals("Rent") && e.date().getMonthValue() == 12);
        assertThat(p.points().getFirst().balance()).isEqualByComparingTo("900.00");
    }

    @Test
    void convertsUsdAndClampsDayToMonthLength() {
        Projection p = service().project(60);

        assertThat(p.events()).anyMatch(e -> e.name().equals("Freelance") && e.date().equals(LocalDate.of(2026, 12, 10))
                && e.amountBase().compareTo(new BigDecimal("500.00")) == 0);
        // Salary on day 31 lands on Feb 28 when February is in range... here Jan 31 and Dec 31.
        assertThat(p.events()).anyMatch(e -> e.name().equals("Salary") && e.date().equals(LocalDate.of(2026, 12, 31)));
        assertThat(p.events()).anyMatch(e -> e.name().equals("Rent") && e.date().equals(LocalDate.of(2027, 1, 5))
                && e.amountBase().signum() < 0);
    }

    @Test
    void tracksLowestPointAndFirstNegativeDay() {
        Projection p = service().project(31);

        // 1000 - 100 (phone, today) + 500 (Dec 10) + 5000 (Dec 31) - 100 (phone Jan 3) - 2000 (rent Jan 5)
        assertThat(p.lowest().balance()).isEqualByComparingTo("900.00");
        assertThat(p.firstNegative()).isNull();
        assertThat(p.endBalance()).isEqualByComparingTo("4300.00");
    }

    @Test
    void reportsFirstNegativeDay() {
        when(assetRepository.findBySpaceIdOrderByIdAsc(1L)).thenReturn(List.of());

        Projection p = service().project(7);

        assertThat(p.firstNegative()).isEqualTo(TODAY);
        assertThat(p.lowest().balance()).isEqualByComparingTo("-100.00");
    }

    @Test
    void rejectsOutOfRangeDays() {
        assertThatThrownBy(() -> service().project(3)).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service().project(400)).isInstanceOf(BadRequestException.class);
    }

    private static ScheduledPayment payment(Long id, String name, int day, String amount, CurrencyCode currency,
                                            PaymentType type) {
        ScheduledPayment p = new ScheduledPayment(1L, 1L, name, day, new BigDecimal(amount), currency, null, type);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }
}
