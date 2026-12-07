package dev.luigrocha.finance.account;

import static dev.luigrocha.finance.space.AccessLevel.EDIT;
import static dev.luigrocha.finance.space.AccessLevel.VIEW;
import static dev.luigrocha.finance.space.Section.ACCOUNTS;
import static dev.luigrocha.finance.space.Section.ASSETS;
import static dev.luigrocha.finance.space.Section.BUDGETS;
import static dev.luigrocha.finance.space.Section.DASHBOARD;
import static dev.luigrocha.finance.space.Section.IMPORT;
import static dev.luigrocha.finance.space.Section.PAYMENTS;
import static dev.luigrocha.finance.space.Section.PLANNING;
import static dev.luigrocha.finance.space.Section.TRANSACTIONS;

import dev.luigrocha.finance.space.RequiresPermission;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/spaces/{spaceId}/accounts")
@Tag(name = "Accounts")
public class AccountController {

    private final AccountService service;

    public AccountController(AccountService service) {
        this.service = service;
    }

    @GetMapping
    @RequiresPermission(section = {DASHBOARD, TRANSACTIONS, IMPORT, BUDGETS, PAYMENTS, ASSETS, PLANNING, ACCOUNTS}, level = VIEW)
    public List<AccountDto> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresPermission(section = ACCOUNTS, level = EDIT)
    public AccountDto create(@Valid @RequestBody CreateAccountRequest request) {
        return service.create(request);
    }
}
