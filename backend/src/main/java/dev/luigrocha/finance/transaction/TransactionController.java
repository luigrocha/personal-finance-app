package dev.luigrocha.finance.transaction;

import static dev.luigrocha.finance.space.AccessLevel.EDIT;
import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static dev.luigrocha.finance.space.Section.DASHBOARD;
import static dev.luigrocha.finance.space.Section.TRANSACTIONS;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.space.RequiresPermission;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/transactions")
@Tag(name = "Transactions")
public class TransactionController {

    private final TransactionService service;

    public TransactionController(TransactionService service) {
        this.service = service;
    }

    @GetMapping
    @RequiresPermission(section = TRANSACTIONS, level = VIEW)
    public List<TransactionDto> search(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Long accountId,
            @RequestParam(required = false) Category category,
            @RequestParam(required = false) Boolean reviewed) {
        return service.search(from, to, accountId, category, reviewed);
    }

    /** How many transactions wait in the "Por revisar" inbox. */
    @GetMapping("/review/count")
    @RequiresPermission(section = {TRANSACTIONS, DASHBOARD}, level = VIEW)
    public ReviewCount pendingReview() {
        return service.pendingReview();
    }

    /** Confirms transactions in bulk (optionally setting a category and learning a rule). */
    @PostMapping("/review")
    @RequiresPermission(section = TRANSACTIONS, level = EDIT)
    public List<TransactionDto> review(@Valid @RequestBody ReviewRequest request) {
        return service.review(request);
    }

    @PatchMapping("/{id}")
    @RequiresPermission(section = TRANSACTIONS, level = EDIT)
    public TransactionDto recategorize(@PathVariable Long id, @Valid @RequestBody UpdateTransactionRequest request) {
        return service.recategorize(id, request);
    }
}
