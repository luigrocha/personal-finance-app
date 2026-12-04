package dev.luigrocha.finance.account;

import dev.luigrocha.finance.common.money.CurrencyCode;

public record AccountDto(Long id, String name, AccountType type, Institution institution,
                         CurrencyCode currency, AccountOwner owner) {

    public static AccountDto from(Account a) {
        return new AccountDto(a.getId(), a.getName(), a.getType(), a.getInstitution(), a.getCurrency(), a.getOwner());
    }
}
