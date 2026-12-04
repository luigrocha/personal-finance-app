package dev.luigrocha.finance.budget;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.math.BigDecimal;

public record BudgetDto(Long id, Category category, BigDecimal monthlyLimit, CurrencyCode currency) {

    static BudgetDto from(Budget b) {
        return new BudgetDto(b.getId(), b.getCategory(), b.getMonthlyLimit(), b.getCurrency());
    }
}
