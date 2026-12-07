package dev.luigrocha.finance.payment;

import dev.luigrocha.finance.asset.Asset;
import dev.luigrocha.finance.asset.AssetService;
import dev.luigrocha.finance.asset.AssetType;
import dev.luigrocha.finance.common.error.ConflictException;
import dev.luigrocha.finance.common.error.ForbiddenException;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.schedule.PaymentType;
import dev.luigrocha.finance.schedule.ScheduledPayment;
import dev.luigrocha.finance.schedule.ScheduledPaymentDeleted;
import dev.luigrocha.finance.schedule.ScheduledPaymentQueries;
import dev.luigrocha.finance.space.AccessLevel;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.Section;
import dev.luigrocha.finance.space.SpaceDeleting;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Mark as paid" for scheduled payments of the current space.
 *
 * <p>When {@code fromAssetId} is given the asset value is adjusted in the asset's currency: decreased for outflows,
 * increased for INCOME. DEBT assets are never touched automatically (the record keeps the link, no delta).
 * Non-debt assets may end up negative; that is allowed and not validated. Deleting the record reverts the exact
 * delta that was applied.
 */
@Service
public class PaymentRecordService {

    static final String CSV_HEADER = "period,paid_on,name,type,amount,currency";

    private final PaymentRecordRepository repository;
    private final ScheduledPaymentQueries scheduled;
    private final AssetService assets;
    private final FxConverter fx;
    private final ApplicationEventPublisher events;
    private final CurrentSpace currentSpace;
    private final CurrentUser currentUser;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public PaymentRecordService(PaymentRecordRepository repository, ScheduledPaymentQueries scheduled,
                                AssetService assets, FxConverter fx, ApplicationEventPublisher events,
                                CurrentSpace currentSpace, CurrentUser currentUser, Clock clock) {
        this.repository = repository;
        this.scheduled = scheduled;
        this.assets = assets;
        this.fx = fx;
        this.events = events;
        this.currentSpace = currentSpace;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PaymentRecordDto> list(YearMonth month) {
        YearMonth period = month != null ? month : YearMonth.now(clock);
        Long spaceId = currentSpace.id();
        Map<Long, ScheduledPayment> byId = scheduledById(spaceId);
        Set<Long> hidden = hiddenScheduledPayments(byId);
        return repository.findBySpaceIdAndPeriodOrderByPaidOnAscIdAsc(spaceId, period.toString()).stream()
                .filter(r -> !hidden.contains(r.getScheduledPaymentId()))
                .map(r -> toDto(r, byId))
                .toList();
    }

    @Transactional
    public PaymentRecordDto pay(Long scheduledPaymentId, PayRequest request) {
        PayRequest r = request != null ? request : PayRequest.EMPTY;
        Long spaceId = currentSpace.id();
        ScheduledPayment payment = scheduled.find(scheduledPaymentId, spaceId)
                .filter(p -> CurrentSpace.isVisible(currentSpace.visibleAccountIds(), p.getAccountId()))
                .orElseThrow(() -> new NotFoundException("Scheduled payment", scheduledPaymentId));

        LocalDate paidOn = r.paidOn() != null ? r.paidOn() : LocalDate.now(clock);
        BigDecimal amount = r.amount() != null ? r.amount() : payment.getAmount();
        YearMonth period = r.period() != null ? r.period() : YearMonth.from(paidOn);
        if (repository.existsByScheduledPaymentIdAndPeriod(payment.getId(), period.toString())) {
            throw alreadyPaid(payment, period);
        }

        BigDecimal delta = null;
        if (r.fromAssetId() != null) {
            requireAssetsEdit("Paying from an asset changes its value");
            Asset asset = assets.require(r.fromAssetId());
            if (asset.getType() != AssetType.DEBT) {
                BigDecimal converted = fx.convert(amount, payment.getCurrency(), asset.getCurrency());
                delta = payment.getType() == PaymentType.INCOME ? converted : converted.negate();
                assets.adjustValue(asset.getId(), delta);
            }
        }

        String note = r.note() == null || r.note().isBlank() ? null : r.note().trim();
        PaymentRecord saved;
        try {
            saved = repository.saveAndFlush(new PaymentRecord(spaceId, currentUser.id(), payment.getId(), period,
                    paidOn, amount, payment.getCurrency(), r.fromAssetId(), delta, note));
        } catch (DataIntegrityViolationException ex) {
            // Concurrent POST for the same (scheduled payment, period): the unique constraint wins.
            throw alreadyPaid(payment, period);
        }
        events.publishEvent(new PaymentRegisterChanged(spaceId));
        return PaymentRecordDto.from(saved, payment.getName());
    }

    @Transactional
    public void delete(Long id) {
        Long spaceId = currentSpace.id();
        PaymentRecord record = repository.findByIdAndSpaceId(id, spaceId)
                .filter(r -> !hiddenScheduledPayments(scheduledById(spaceId)).contains(r.getScheduledPaymentId()))
                .orElseThrow(() -> new NotFoundException("Payment record", id));
        if (record.getAssetDelta() != null) {
            requireAssetsEdit("Deleting this record gives the amount back to its asset");
        }
        undo(record);
        repository.flush();
        events.publishEvent(new PaymentRegisterChanged(spaceId));
    }

    /**
     * A scheduled payment is about to be deleted: undo its records first, reverting the asset adjustments they made
     * (the foreign key would otherwise delete them and leave the asset values changed).
     */
    @EventListener
    public void onScheduledPaymentDeleted(ScheduledPaymentDeleted event) {
        List<PaymentRecord> records = repository.findBySpaceIdAndScheduledPaymentId(event.spaceId(),
                event.scheduledPaymentId());
        if (records.isEmpty()) {
            return;
        }
        if (records.stream().anyMatch(r -> r.getAssetDelta() != null)) {
            requireAssetsEdit("Its payment records changed an asset; deleting it gives the amounts back");
        }
        records.forEach(this::undo);
        repository.flush();
        events.publishEvent(new PaymentRegisterChanged(event.spaceId()));
    }

    /** The space is being deleted: its records go first (asset values do not matter, the assets go too). */
    @EventListener
    @Order(SpaceDeleting.LEAVES)
    @Transactional
    public void onSpaceDeleting(SpaceDeleting event) {
        repository.deleteBySpaceId(event.spaceId());
    }

    private void undo(PaymentRecord record) {
        if (record.getFromAssetId() != null && record.getAssetDelta() != null) {
            assets.adjustValueIfPresent(record.getFromAssetId(), record.getAssetDelta().negate());
        }
        repository.delete(record);
    }

    /** All records of the current space, newest first, as CSV ({@value #CSV_HEADER}). */
    @Transactional(readOnly = true)
    public String exportCsv() {
        Long spaceId = currentSpace.id();
        return csv(spaceId, hiddenScheduledPayments(scheduledById(spaceId)));
    }

    /**
     * The whole register of one space as CSV, whoever is asking: only for the file export listener (system work),
     * never to answer a member's request.
     */
    @Transactional(readOnly = true)
    public String csvFor(Long spaceId) {
        return csv(spaceId, Set.of());
    }

    private String csv(Long spaceId, Set<Long> hidden) {
        Map<Long, ScheduledPayment> byId = scheduledById(spaceId);
        StringBuilder csv = new StringBuilder(CSV_HEADER).append('\n');
        for (PaymentRecord r : repository.findBySpaceIdOrderByPeriodDescPaidOnDescIdDesc(spaceId)) {
            if (hidden.contains(r.getScheduledPaymentId())) {
                continue;
            }
            ScheduledPayment p = byId.get(r.getScheduledPaymentId());
            csv.append(r.getPeriod()).append(',')
                    .append(r.getPaidOn()).append(',')
                    .append(escape(p != null ? p.getName() : "")).append(',')
                    .append(p != null ? p.getType().name() : "").append(',')
                    .append(r.getAmount().toPlainString()).append(',')
                    .append(r.getCurrency().name()).append('\n');
        }
        return csv.toString();
    }

    private Map<Long, ScheduledPayment> scheduledById(Long spaceId) {
        return scheduled.forSpace(spaceId).stream()
                .collect(Collectors.toMap(ScheduledPayment::getId, Function.identity()));
    }

    /** Scheduled payments charged to an account the current member cannot see: their records are hidden too. */
    private Set<Long> hiddenScheduledPayments(Map<Long, ScheduledPayment> byId) {
        Optional<Set<Long>> visible = currentSpace.visibleAccountIds();
        return byId.values().stream()
                .filter(p -> !CurrentSpace.isVisible(visible, p.getAccountId()))
                .map(ScheduledPayment::getId)
                .collect(Collectors.toSet());
    }

    private static PaymentRecordDto toDto(PaymentRecord r, Map<Long, ScheduledPayment> byId) {
        ScheduledPayment p = byId.get(r.getScheduledPaymentId());
        return PaymentRecordDto.from(r, p != null ? p.getName() : null);
    }

    /**
     * Moving money in or out of an asset is an asset write: {@code PAYMENTS EDIT} (checked by the handler) is not
     * enough, the member also needs {@code ASSETS EDIT} (ADR 0011, security review #4). Depends on the request body,
     * so it is checked here rather than by an annotation.
     */
    private void requireAssetsEdit(String why) {
        if (!currentSpace.allows(Section.ASSETS, AccessLevel.EDIT)) {
            throw new ForbiddenException(why + ": that needs edit access to Patrimonio (ASSETS EDIT)");
        }
    }

    private static ConflictException alreadyPaid(ScheduledPayment payment, YearMonth period) {
        return new ConflictException("Scheduled payment " + payment.getId() + " is already marked as paid for "
                + period);
    }

    /**
     * One text cell (the payment's name; dates, enums and amounts are written as they are, so numbers stay numeric).
     * A cell starting with {@code = + - @}, tab or CR would run as a formula in Excel or Sheets (CSV injection,
     * security review #10): it gets a leading {@code '}. Then the usual RFC 4180 quoting.
     */
    static String escape(String value) {
        String cell = !value.isEmpty() && FORMULA_START.indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        if (cell.contains(",") || cell.contains("\"") || cell.contains("\n") || cell.contains("\r")) {
            return '"' + cell.replace("\"", "\"\"") + '"';
        }
        return cell;
    }

    private static final String FORMULA_START = "=+-@\t\r";
}
