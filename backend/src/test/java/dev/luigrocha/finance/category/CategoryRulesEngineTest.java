package dev.luigrocha.finance.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.luigrocha.finance.category.CategoryRulesEngine.RuleDefinition;
import java.util.List;
import org.junit.jupiter.api.Test;

class CategoryRulesEngineTest {

    @Test
    void higherPriorityWinsRegardlessOfOrder() {
        CategoryRulesEngine engine = new CategoryRulesEngine(List.of(
                new RuleDefinition("AMAZON", Category.ONLINE_SHOPPING, 10),
                new RuleDefinition("AMAZON PRIME", Category.SUBSCRIPTIONS, 50)));

        assertThat(engine.categorize("AMAZON PRIME CANAIS")).isEqualTo(Category.SUBSCRIPTIONS);
        assertThat(engine.categorize("AMAZON MARKETPLACE")).isEqualTo(Category.ONLINE_SHOPPING);
    }

    @Test
    void matchingIsCaseAndAccentInsensitive() {
        CategoryRulesEngine engine = new CategoryRulesEngine(List.of(
                new RuleDefinition("PAO DE ACUCAR", Category.GROCERIES, 10),
                new RuleDefinition("\\bBAR\\b", Category.DINING_OUT, 10)));

        assertThat(engine.categorize("Pão de Açúcar 123")).isEqualTo(Category.GROCERIES);
        assertThat(engine.categorize("bar do exemplo")).isEqualTo(Category.DINING_OUT);
        assertThat(engine.categorize("BARBEARIA DEMO")).isEqualTo(Category.OTHER);
    }

    @Test
    void fallsBackToOther() {
        CategoryRulesEngine engine = new CategoryRulesEngine(List.of());
        assertThat(engine.categorize("ANYTHING")).isEqualTo(Category.OTHER);
        assertThat(engine.categorize(null)).isEqualTo(Category.OTHER);
    }

    @Test
    void rejectsInvalidRegex() {
        assertThatThrownBy(() -> CategoryRulesEngine.compile("(unclosed"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageStartingWith("Invalid regex pattern");
    }
}
