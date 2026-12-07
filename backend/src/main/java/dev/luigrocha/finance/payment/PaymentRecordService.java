package dev.luigrocha.finance.payment;

import dev.luigrocha.finance.asset.Asset;
import dev.luigrocha.finance.asset.AssetService;
import dev.luigrocha.finance.asset.AssetType;
import dev.luigrocha.finance.common.error.ConflictException;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.common.money.FxConverter;
import dev.luigrocha.finance.schedule.PaymentType;
import dev.luigrocha.finance.schedule.ScheduledPayment;
import dev.luigrocha.finance.schedule.ScheduledPaymentDeleted;
import dev.luigrocha.finance.schedule.ScheduledPaymentQueries;
import dev.luigrocha.finance.user.CurrentUser;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * "Mark as paid" for scheduled payments of the current user.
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
    private final CurrentUser currentUser;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public PaymentRecordService(PaymentRecordRepository repository, ScheduledPaymentQueries scheduled,
                                AssetService assets, FxConverter fx, ApplicationEventPublisher events,
                                CurrentUser currentUser, Clock clock) {
        this.repository = repository;
        this.scheduled = scheduled;
        this.assets = assets;
        this.fx = fx;
        this.events = events;
        this.currentUser = currentUser;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<PaymentRecordDto> list(YearMonth month) {
        YearMonth period = month != null ? month : YearMonth.now(clock);
        Long userId = currentUser.id();
        Map<Long, ScheduledPayment> byId = scheduledById(userId);
        return repository.findByUserIdAndPeriodOrderByPaidOnAscIdAsc(userId, period.toString()).stream()
                .map(r -> toDto(r, byId))
                .toList();
    }

    @Transactional
    public PaymentRecordDto pay(Long scheduledPaymentId, PayRequest request) {
        PayRequest r = request != null ? request : PayRequest.EMPTY;
        Long userId = currentUser.id();
        ScheduledPayment payment = scheduled.find(scheduledPaymentId, userId)
                .orElseThrow(() -> new NotFoundException("Scheduled payment", scheduledPaymentId));

        LocalDate paidOn = r.paidOn() != null ? r.paidOn() : LocalDate.now(clock);
        BigDecimal amount = r.amount() != null ? r.amount() : payment.getAmount();
        YearMonth period = r.period() != null ? r.period() : YearMonth.from(paidOn);
        if (repository.existsByScheduledPaymentIdAndPeriod(payment.getId(), period.toString())) {
            throw alreadyPaid(payment, period);
        }

        BigDecimal delta = null;
        if (r.fromAssetId() != null) {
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
            saved = repository.saveAndFlush(new PaymentRecord(userId, payment.getId(), period, paidOn, amount,
                    payment.getCurrency(), r.fromAssetId(), delta, note));
        } catch (DataIntegrityViolationException ex) {
            // Concurrent POST for the same (scheduled payment, period): the unique constraint wins.
            throw alreadyPaid(payment, period);
        }
        events.publishEvent(new PaymentRegisterChanged(userId));
        return PaymentRecordDto.from(saved, payment.getName());
    }

    @Transactional
    public void delete(Long id) {
        Long userId = currentUser.id();
        PaymentRecord record = repository.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException("Payment record", id));
        undo(record);
        repository.flush();
        events.publishEvent(new PaymentRegisterChanged(userId));
    }

    /**
     * A scheduled payment is about to be deleted: undo its records first, reverting the asset adjustments they made
     * (the foreign key would otherwise delete them and leave the asset values changed).
     */
    @EventListener
    public void onScheduledPaymentDeleted(ScheduledPaymentDeleted event) {
        List<PaymentRecord> records = repository.findByUserIdAndScheduledPaymentId(event.userId(),
                event.scheduledPaymentId());
        if (records.isEmpty()) {
            return;
        }
        records.forEach(this::undo);
        repository.flush();
        events.publishEvent(new PaymentRegisterChanged(event.userId()));
    }

    private void undo(PaymentRecord record) {
        if (record.getFromAssetId() != null && record.getAssetDelta() != null) {
            assets.adjustValueIfPresent(record.getFromAssetId(), record.getAssetDelta().negate());
        }
        repository.delete(record);
    }

    /** All records of the current user, newest first, as CSV ({@value #CSV_HEADER}). */
    @Transactional(readOnly = true)
    public String exportCsv() {
        return csvFor(currentUser.id());
    }

    /** The register of one user as CSV; used by the export endpoint and the file export listener. */
    @Transactional(readOnly = true)
    public String csvFor(Long userId) {
        Map<Long, ScheduledPayment> byId = scheduledById(userId);
        StringBuilder csv = new StringBuilder(CSV_HEADER).append('\n');
        for (PaymentRecord r : repository.findByUserIdOrderByPeriodDescPaidOnDescIdDesc(userId)) {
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

    private Map<Long, ScheduledPayment> scheduledById(Long userId) {
        return scheduled.forUser(userId).stream()
                .collect(Collectors.toMap(ScheduledPayment::getId, Function.identity()));
    }

    private static PaymentRecordDto toDto(PaymentRecord r, Map<Long, ScheduledPayment> byId) {
        ScheduledPayment p = byId.get(r.getScheduledPaymentId());
        return PaymentRecordDto.from(r, p != null ? p.getName() : null);
    }

    private static ConflictException alreadyPaid(ScheduledPayment payment, YearMonth period) {
        return new ConflictException("Scheduled payment " + payment.getId() + " is already marked as paid for "
                + period);
    }

    static String escape(String value) {
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return '"' + value.replace("\"", "\"\"") + '"';
        }
        return value;
    }
}
