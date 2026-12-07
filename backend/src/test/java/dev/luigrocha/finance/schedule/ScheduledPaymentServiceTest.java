package dev.luigrocha.finance.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import dev.luigrocha.finance.account.AccountService;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.schedule.ScheduledPaymentDto.PaidThisMonth;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

class ScheduledPaymentServiceTest {

    private static final Clock DEC_6_2026 = Clock.fixed(Instant.parse("2026-12-06T12:00:00Z"), ZoneOffset.UTC);

    private final ScheduledPaymentRepository repository = mock(ScheduledPaymentRepository.class);
    private final PaymentStatusLookup paymentStatus = mock(PaymentStatusLookup.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private final CurrentSpace currentSpace = mock(CurrentSpace.class);
    private ScheduledPaymentService service;
    private ScheduledPayment rent;

    @BeforeEach
    void setUp() {
        when(currentUser.id()).thenReturn(1L);
        when(currentSpace.id()).thenReturn(1L);
        rent = new ScheduledPayment(1L, 1L, "Rent", 5, new BigDecimal("2300.00"), CurrencyCode.BRL, null,
                PaymentType.RENT);
        ReflectionTestUtils.setField(rent, "id", 3L);
        when(repository.findByIdAndSpaceId(3L, 1L)).thenReturn(Optional.of(rent));
        service = new ScheduledPaymentService(repository, mock(AccountService.class), paymentStatus, events,
                currentSpace, currentUser, DEC_6_2026);
    }

    @Test
    void paidStatusComesFromThePortForTheCurrentMonth() {
        when(repository.findBySpaceIdOrderByDayOfMonthAscIdAsc(1L)).thenReturn(List.of(rent));
        when(paymentStatus.paidIn(1L, YearMonth.of(2026, 12)))
                .thenReturn(Map.of(3L, new PaidThisMonth(10L, LocalDate.of(2026, 12, 5))));

        assertThat(service.list()).singleElement()
                .satisfies(dto -> assertThat(dto.paidThisMonth().recordId()).isEqualTo(10L));
    }

    @Test
    void deleteAnnouncesItBeforeRemovingThePayment() {
        service.delete(3L);

        InOrder order = inOrder(events, repository);
        order.verify(events).publishEvent(new ScheduledPaymentDeleted(1L, 3L));
        order.verify(repository).delete(rent);
    }

    @Test
    void deleteOfAnUnknownPaymentPublishesNothing() {
        when(repository.findByIdAndSpaceId(99L, 1L)).thenReturn(Optional.empty());

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.delete(99L))
                .isInstanceOf(dev.luigrocha.finance.common.error.NotFoundException.class);
        org.mockito.Mockito.verify(events, org.mockito.Mockito.never()).publishEvent(any(Object.class));
    }
}
