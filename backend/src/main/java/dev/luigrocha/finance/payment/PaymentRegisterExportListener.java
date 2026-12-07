package dev.luigrocha.finance.payment;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Writes {@code registro_pagos.csv} once the change is committed: a rolled-back payment never reaches the file,
 * and the service that marks payments knows nothing about files.
 */
@Component
public class PaymentRegisterExportListener {

    private final PaymentRecordService records;
    private final PaymentRegisterExporter exporter;

    public PaymentRegisterExportListener(PaymentRecordService records, PaymentRegisterExporter exporter) {
        this.records = records;
        this.exporter = exporter;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void onRegisterChanged(PaymentRegisterChanged event) {
        if (exporter.enabled()) {
            exporter.write(records.csvFor(event.spaceId()));
        }
    }
}
