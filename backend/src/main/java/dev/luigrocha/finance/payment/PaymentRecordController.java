package dev.luigrocha.finance.payment;

import static dev.luigrocha.finance.space.AccessLevel.EDIT;
import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static dev.luigrocha.finance.space.Section.PAYMENTS;

import dev.luigrocha.finance.space.RequiresPermission;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.YearMonth;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/spaces/{spaceId}")
@Tag(name = "Payments calendar")
public class PaymentRecordController {

    private static final MediaType TEXT_CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final PaymentRecordService service;

    public PaymentRecordController(PaymentRecordService service) {
        this.service = service;
    }

    /** @param month {@code yyyy-MM}; defaults to the current month */
    @GetMapping("/payment-records")
    @RequiresPermission(section = PAYMENTS, level = VIEW)
    public List<PaymentRecordDto> list(
            @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return service.list(month);
    }

    @PostMapping("/scheduled-payments/{id}/pay")
    @RequiresPermission(section = PAYMENTS, level = EDIT)
    public ResponseEntity<PaymentRecordDto> pay(@PathVariable Long spaceId, @PathVariable Long id,
                                                @Valid @RequestBody(required = false) PayRequest request) {
        PaymentRecordDto created = service.pay(id, request);
        return ResponseEntity.created(URI.create("/api/v1/spaces/" + spaceId + "/payment-records/" + created.id()))
                .body(created);
    }

    @DeleteMapping("/payment-records/{id}")
    @RequiresPermission(section = PAYMENTS, level = EDIT)
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/payment-records/export.csv")
    @RequiresPermission(section = PAYMENTS, level = VIEW)
    public ResponseEntity<String> export() {
        return ResponseEntity.ok()
                .contentType(TEXT_CSV)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"registro_pagos.csv\"")
                .body(service.exportCsv());
    }
}
