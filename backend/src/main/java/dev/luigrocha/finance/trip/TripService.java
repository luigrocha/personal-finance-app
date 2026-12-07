package dev.luigrocha.finance.trip;

import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.trip.TripDto.LineDto;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.SpaceDeleting;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Trips with a budget per line, the expenses logged against them and the pace of spending. */
@Service
public class TripService {

    /** A line is "over pace" when its share is this much above the share of the trip already elapsed. */
    static final BigDecimal PACE_TOLERANCE = new BigDecimal("0.10");

    private final TripRepository trips;
    private final TripExpenseRepository expenses;
    private final FxConverter fx;
    private final CurrentSpace currentSpace;
    private final CurrentUser currentUser;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public TripService(TripRepository trips, TripExpenseRepository expenses, FxConverter fx, CurrentSpace currentSpace,
                       CurrentUser currentUser, ApplicationEventPublisher events, Clock clock) {
        this.trips = trips;
        this.expenses = expenses;
        this.fx = fx;
        this.currentSpace = currentSpace;
        this.currentUser = currentUser;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<TripDto> list() {
        List<Trip> own = trips.findBySpaceIdOrderByStartDateDesc(currentSpace.id());
        Map<Long, List<TripExpense>> byTrip = own.isEmpty() ? Map.of()
                : expenses.findByTripIdIn(own.stream().map(Trip::getId).toList()).stream()
                        .collect(Collectors.groupingBy(TripExpense::getTripId));
        return own.stream().map(t -> toDto(t, byTrip.getOrDefault(t.getId(), List.of()))).toList();
    }

    @Transactional
    public TripDto create(TripRequest r) {
        Trip trip = new Trip(currentSpace.id(), currentUser.id(), r.name().trim(), r.startDate(), r.endDate(),
                r.currency());
        r.lines().forEach(l -> trip.addLine(l.name().trim(), l.limit()));
        return toDto(trips.save(trip), List.of());
    }

    @Transactional
    public TripDto update(Long id, TripRequest r) {
        Trip trip = require(id);
        trip.update(r.name().trim(), r.startDate(), r.endDate(), r.currency());
        Set<Long> kept = new HashSet<>();
        for (int i = 0; i < r.lines().size(); i++) {
            TripRequest.Line l = r.lines().get(i);
            if (l.id() == null) {
                trip.addLine(l.name().trim(), l.limit());
                continue;
            }
            TripBudgetLine line = trip.getLines().stream().filter(x -> x.getId().equals(l.id())).findFirst()
                    .orElseThrow(() -> new BadRequestException("Unknown budget line " + l.id()));
            line.update(l.name().trim(), l.limit(), i);
            kept.add(line.getId());
        }
        trip.getLines().removeIf(line -> line.getId() != null && !kept.contains(line.getId()));
        trips.saveAndFlush(trip);
        return toDto(trip, expenses.findByTripIdOrderBySpentOnDescIdDesc(id));
    }

    @Transactional
    public void delete(Long id) {
        Trip trip = require(id);
        expenses.deleteByTripId(trip.getId());
        trips.delete(trip);
        events.publishEvent(new TripDeleted(trip.getSpaceId(), trip.getId()));
    }

    @Transactional(readOnly = true)
    public List<ExpenseDto> expenses(Long tripId) {
        Trip trip = require(tripId);
        Map<Long, String> names = trip.getLines().stream()
                .collect(Collectors.toMap(TripBudgetLine::getId, TripBudgetLine::getName));
        return expenses.findByTripIdOrderBySpentOnDescIdDesc(tripId).stream()
                .map(e -> new ExpenseDto(e.getId(), e.getLineId(), names.get(e.getLineId()), e.getSpentOn(),
                        e.getDescription(), e.getAmount()))
                .toList();
    }

    @Transactional
    public TripDto addExpense(Long tripId, ExpenseRequest r) {
        Trip trip = require(tripId);
        if (trip.getLines().stream().noneMatch(l -> l.getId().equals(r.lineId()))) {
            throw new BadRequestException("'lineId' is not a line of this trip");
        }
        expenses.save(new TripExpense(tripId, r.lineId(), r.date(), r.description().trim(),
                r.amount().setScale(2, RoundingMode.HALF_UP)));
        return toDto(trip, expenses.findByTripIdOrderBySpentOnDescIdDesc(tripId));
    }

    @Transactional
    public TripDto deleteExpense(Long tripId, Long expenseId) {
        Trip trip = require(tripId);
        TripExpense e = expenses.findByIdAndTripId(expenseId, tripId)
                .orElseThrow(() -> new NotFoundException("Trip expense", expenseId));
        expenses.delete(e);
        expenses.flush();
        return toDto(trip, expenses.findByTripIdOrderBySpentOnDescIdDesc(tripId));
    }

    @EventListener
    @Order(SpaceDeleting.LEAVES)
    @Transactional
    public void onSpaceDeleting(SpaceDeleting event) {
        trips.deleteBySpaceId(event.spaceId());
    }

    TripDto toDto(Trip t, List<TripExpense> all) {
        LocalDate today = LocalDate.now(clock);
        int totalDays = (int) ChronoUnit.DAYS.between(t.getStartDate(), t.getEndDate()) + 1;
        String status;
        int day;
        if (today.isBefore(t.getStartDate())) {
            status = "UPCOMING";
            day = 0;
        } else if (today.isAfter(t.getEndDate())) {
            status = "FINISHED";
            day = totalDays;
        } else {
            status = "ONGOING";
            day = (int) ChronoUnit.DAYS.between(t.getStartDate(), today) + 1;
        }
        BigDecimal expected = BigDecimal.valueOf(day).divide(BigDecimal.valueOf(totalDays), 4, RoundingMode.HALF_UP);

        Map<Long, BigDecimal> spentByLine = all.stream().collect(
                Collectors.groupingBy(TripExpense::getLineId,
                        Collectors.reducing(BigDecimal.ZERO, TripExpense::getAmount, BigDecimal::add)));
        List<LineDto> lines = t.getLines().stream().map(l -> {
            BigDecimal spent = spentByLine.getOrDefault(l.getId(), BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            BigDecimal share = l.getLimitAmount().signum() == 0 ? BigDecimal.ZERO
                    : spent.divide(l.getLimitAmount(), 4, RoundingMode.HALF_UP);
            boolean over = share.compareTo(BigDecimal.ONE) > 0
                    || (day > 0 && share.compareTo(expected.add(PACE_TOLERANCE)) > 0);
            return new LineDto(l.getId(), l.getName(), l.getLimitAmount(), spent,
                    l.getLimitAmount().subtract(spent), share, over);
        }).toList();

        BigDecimal limit = lines.stream().map(LineDto::limit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal spent = lines.stream().map(LineDto::spent).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new TripDto(t.getId(), t.getName(), t.getStartDate(), t.getEndDate(), t.getCurrency(), status, day,
                totalDays, expected, limit, spent, limit.subtract(spent), fx.toBase(limit, t.getCurrency()),
                fx.toBase(spent, t.getCurrency()), lines);
    }

    private Trip require(Long id) {
        return trips.findByIdAndSpaceId(id, currentSpace.id()).orElseThrow(() -> new NotFoundException("Trip", id));
    }
}
