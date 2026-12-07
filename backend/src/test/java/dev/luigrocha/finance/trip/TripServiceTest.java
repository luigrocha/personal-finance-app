package dev.luigrocha.finance.trip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class TripServiceTest {

    private final TripRepository trips = mock(TripRepository.class);
    private final TripExpenseRepository expenses = mock(TripExpenseRepository.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final CurrentSpace currentSpace = mock(CurrentSpace.class);
    private final List<TripExpense> stored = new ArrayList<>();
    private Trip trip;

    @BeforeEach
    void setUp() {
        when(currentUser.id()).thenReturn(1L);
        when(currentSpace.id()).thenReturn(1L);
        trip = new Trip(1L, 1L, "Demo trip", LocalDate.of(2026, 12, 16), LocalDate.of(2027, 1, 14), CurrencyCode.USD);
        ReflectionTestUtils.setField(trip, "id", 9L);
        TripBudgetLine food = trip.addLine("Food", new BigDecimal("1000.00"));
        TripBudgetLine gifts = trip.addLine("Gifts", new BigDecimal("200.00"));
        ReflectionTestUtils.setField(food, "id", 1L);
        ReflectionTestUtils.setField(gifts, "id", 2L);
        when(trips.findByIdAndSpaceId(9L, 1L)).thenReturn(Optional.of(trip));
        when(trips.findBySpaceIdOrderByStartDateDesc(1L)).thenReturn(List.of(trip));
        when(expenses.findByTripIdIn(any())).thenReturn(stored);
        when(expenses.findByTripIdOrderBySpentOnDescIdDesc(9L)).thenReturn(stored);
        when(expenses.save(any())).thenAnswer(inv -> {
            stored.add(inv.getArgument(0));
            return inv.getArgument(0);
        });
    }

    private TripService on(String isoDay) {
        Clock clock = Clock.fixed(Instant.parse(isoDay + "T12:00:00Z"), ZoneOffset.UTC);
        return new TripService(trips, expenses, new FxConverter(new BigDecimal("5.00")), currentSpace,
                currentUser, event -> { }, clock);
    }

    @Test
    void beforeTheTripNothingIsOverPace() {
        TripDto dto = on("2026-12-06").list().getFirst();

        assertThat(dto.status()).isEqualTo("UPCOMING");
        assertThat(dto.day()).isZero();
        assertThat(dto.totalDays()).isEqualTo(30);
        assertThat(dto.limit()).isEqualByComparingTo("1200.00");
        assertThat(dto.baseLimit()).isEqualByComparingTo("6000.00");
        assertThat(dto.lines()).noneMatch(TripDto.LineDto::overPace);
    }

    @Test
    void tracksSpendingAgainstThePaceOfTheTrip() {
        TripService service = on("2026-12-21"); // day 6 of 30 -> 20% expected
        service.addExpense(9L, new ExpenseRequest(1L, LocalDate.of(2026, 12, 17), " Dinner ", new BigDecimal("150")));
        TripDto dto = service.addExpense(9L, new ExpenseRequest(2L, LocalDate.of(2026, 12, 20), "Gifts", new BigDecimal("90")));

        assertThat(dto.status()).isEqualTo("ONGOING");
        assertThat(dto.day()).isEqualTo(6);
        assertThat(dto.expectedShare()).isEqualByComparingTo("0.2");
        assertThat(dto.spent()).isEqualByComparingTo("240.00");
        assertThat(dto.remaining()).isEqualByComparingTo("960.00");
        TripDto.LineDto food = dto.lines().getFirst();
        TripDto.LineDto gifts = dto.lines().get(1);
        assertThat(food.share()).isEqualByComparingTo("0.15");
        assertThat(food.overPace()).isFalse();
        assertThat(gifts.share()).isEqualByComparingTo("0.45");
        assertThat(gifts.overPace()).isTrue(); // 45% > 20% + 10 points
        assertThat(stored.getFirst().getDescription()).isEqualTo("Dinner");
    }

    @Test
    void rejectsAnExpenseOnALineOfAnotherTrip() {
        assertThatThrownBy(() -> on("2026-12-21").addExpense(9L,
                new ExpenseRequest(77L, LocalDate.of(2026, 12, 17), "X", BigDecimal.TEN)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void unknownTripOrExpenseIs404() {
        TripService service = on("2026-12-21");
        assertThatThrownBy(() -> service.expenses(5L)).isInstanceOf(NotFoundException.class);
        when(expenses.findByIdAndTripId(3L, 9L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.deleteExpense(9L, 3L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void createKeepsTheLinesInOrderAndDeleteRemovesExpenses() {
        when(trips.save(any())).thenAnswer(inv -> inv.getArgument(0));
        TripDto created = on("2026-12-06").create(new TripRequest("New", LocalDate.of(2027, 2, 1),
                LocalDate.of(2027, 2, 3), CurrencyCode.BRL, List.of(new TripRequest.Line(null, "A", BigDecimal.TEN),
                        new TripRequest.Line(null, "B", BigDecimal.ONE))));
        assertThat(created.lines()).extracting(TripDto.LineDto::name).containsExactly("A", "B");
        assertThat(created.totalDays()).isEqualTo(3);

        on("2026-12-06").delete(9L);
        verify(expenses).deleteByTripId(9L);
        verify(trips).delete(trip);
    }
}
