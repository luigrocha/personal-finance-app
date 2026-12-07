package dev.luigrocha.finance.dashboard;

import dev.luigrocha.finance.asset.AssetService;
import dev.luigrocha.finance.asset.Liquidity;
import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.dashboard.Projection.Event;
import dev.luigrocha.finance.dashboard.Projection.Point;
import dev.luigrocha.finance.payment.PaymentRecord;
import dev.luigrocha.finance.payment.PaymentRecordQueries;
import dev.luigrocha.finance.schedule.PaymentType;
import dev.luigrocha.finance.schedule.ScheduledPayment;
import dev.luigrocha.finance.schedule.ScheduledPaymentQueries;
import dev.luigrocha.finance.space.AccessLevel;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.Section;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Day-by-day projection of liquid cash from scheduled payments (see {@link Projection}). */
@Service
public class ProjectionService {

    static final int MIN_DAYS = 7;
    static final int MAX_DAYS = 365;

    private final ScheduledPaymentQueries schedule;
    private final PaymentRecordQueries records;
    private final AssetService assets;
    private final FxConverter fx;
    private final CurrentSpace currentSpace;
    private final Clock clock;

    public ProjectionService(ScheduledPaymentQueries schedule, PaymentRecordQueries records,
                             AssetService assets, FxConverter fx, CurrentSpace currentSpace, Clock clock) {
        this.schedule = schedule;
        this.records = records;
        this.assets = assets;
        this.fx = fx;
        this.currentSpace = currentSpace;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Projection project(int days) {
        if (days < MIN_DAYS || days > MAX_DAYS) {
            throw new BadRequestException("'days' must be between " + MIN_DAYS + " and " + MAX_DAYS);
        }
        Long spaceId = currentSpace.id();
        LocalDate today = LocalDate.now(clock);
        LocalDate end = today.plusDays(days - 1L);
        YearMonth current = YearMonth.from(today);
        Set<Long> paidThisMonth = records.recordsIn(spaceId, current)
                .stream().map(PaymentRecord::getScheduledPaymentId).collect(Collectors.toSet());

        List<Event> events = new ArrayList<>();
        Optional<Set<Long>> visible = currentSpace.visibleAccountIds();
        for (ScheduledPayment p : schedule.forSpace(spaceId)) {
            if (!CurrentSpace.isVisible(visible, p.getAccountId())) {
                continue; // charged to an account the member cannot see (ADR 0011)
            }
            for (YearMonth ym = current; !ym.isAfter(YearMonth.from(end)); ym = ym.plusMonths(1)) {
                LocalDate due = ym.atDay(Math.min(p.getDayOfMonth(), ym.lengthOfMonth()));
                if (ym.equals(current) && paidThisMonth.contains(p.getId())) {
                    continue;
                }
                boolean overdue = due.isBefore(today);
                LocalDate on = overdue ? today : due;
                if (on.isAfter(end)) {
                    continue;
                }
                BigDecimal base = fx.toBase(p.getAmount(), p.getCurrency());
                boolean income = p.getType() == PaymentType.INCOME;
                events.add(new Event(on, p.getId(), p.getName(), p.getType(), p.getCurrency(), p.getAmount(),
                        income ? base : base.negate(), overdue));
            }
        }
        events.sort(Comparator.comparing(Event::date).thenComparing(e -> e.amountBase().signum() < 0)
                .thenComparing(Event::name));

        // Without ASSETS >= VIEW the liquid assets stay hidden (ADR 0011, security review #3): the projection then
        // starts from zero and shows only the scheduled flows.
        boolean includesAssets = currentSpace.allows(Section.ASSETS, AccessLevel.VIEW);
        BigDecimal start = !includesAssets ? BigDecimal.ZERO.setScale(2) : assets.currentSpaceAssets().stream()
                .filter(a -> a.getLiquidity() == Liquidity.HIGH)
                .map(a -> fx.toBase(a.getValue(), a.getCurrency()))
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);

        List<Point> points = new ArrayList<>(days);
        BigDecimal balance = start;
        Point lowest = null;
        LocalDate firstNegative = null;
        int i = 0;
        for (LocalDate d = today; !d.isAfter(end); d = d.plusDays(1)) {
            while (i < events.size() && events.get(i).date().equals(d)) {
                balance = balance.add(events.get(i++).amountBase());
            }
            Point point = new Point(d, balance);
            points.add(point);
            if (lowest == null || balance.compareTo(lowest.balance()) < 0) {
                lowest = point;
            }
            if (firstNegative == null && balance.signum() < 0) {
                firstNegative = d;
            }
        }
        return new Projection(today, days, CurrencyCode.BRL, fx.usdRate(), start, balance, lowest, firstNegative,
                points, events, includesAssets);
    }
}
