package dev.luigrocha.finance.dashboard;

import static org.assertj.core.api.Assertions.assertThat;

import dev.luigrocha.finance.category.Category;
import dev.luigrocha.finance.common.money.CurrencyCode;
import dev.luigrocha.finance.schedule.PaymentType;
import dev.luigrocha.finance.schedule.ScheduledPayment;
import java.math.BigDecimal;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DashboardDataCategoryTest {

    @ParameterizedTest
    @CsvSource({
            "Rent, RENT, RENT",
            "Internet, UTILITY, UTILITIES",
            "Streaming, SUBSCRIPTION, SUBSCRIPTIONS",
            "Condominio, OTHER, CONDO",
            "Meal card (comida), OTHER, GROCERIES",
            "Vale Refeição e Alimentação, OTHER, GROCERIES",
            "Gym, OTHER, OTHER"
    })
    void mapsFixedPaymentsToCategories(String name, PaymentType type, Category expected) {
        ScheduledPayment p = new ScheduledPayment(1L, 1L, name, 5, new BigDecimal("10.00"), CurrencyCode.BRL, null, type);
        assertThat(DashboardData.categoryOf(p)).isEqualTo(expected);
    }
}
