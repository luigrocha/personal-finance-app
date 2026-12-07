package dev.luigrocha.finance.category;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.luigrocha.finance.category.CategoryRulesEngine.RuleDefinition;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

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

    /** Security review #7: the reported catastrophic-backtracking pattern, on a 60-character description. */
    @Test
    @Timeout(5)
    void aBacktrackingPatternCannotHangCategorization() {
        String evil = "(?:.*?){20}!";
        CategoryRulesEngine engine = new CategoryRulesEngine(List.of(new RuleDefinition(evil, Category.OTHER, 1000),
                new RuleDefinition("MERCADO", Category.GROCERIES, 10)));
        long start = System.nanoTime();
        for (int i = 0; i < 50; i++) {
            assertThat(engine.categorize("MERCADO DEMO " + "X".repeat(47))).isEqualTo(Category.GROCERIES);
        }
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        CategoryRulesEngine.compile(evil); // accepted: RE2/J runs it in linear time
    }

    @Test
    void theDefaultRulesAndLearnedLiteralsCompileWithRe2() {
        DefaultCategoryRules.RULES.forEach(r -> CategoryRulesEngine.compile(r.pattern()));
        String learned = Pattern.quote("PAG*LOJA (DEMO) 1+1 \\E $5.00");
        CategoryRulesEngine engine = new CategoryRulesEngine(List.of(new RuleDefinition(learned, Category.HEALTH, 200)));
        assertThat(engine.categorize("pag*loja (demo) 1+1 \\E $5.00 extra")).isEqualTo(Category.HEALTH);
        assertThat(engine.categorize("PAG LOJA DEMO 11")).isEqualTo(Category.OTHER);
    }

    @Test
    void rejectsLongPatternsAndFeaturesWithoutLinearTimeMatching() {
        assertThatThrownBy(() -> CategoryRulesEngine.compile("A".repeat(CategoryRulesEngine.MAX_PATTERN_LENGTH + 1)))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("longer than");
        assertThatThrownBy(() -> CategoryRulesEngine.compile("(A)\\1"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> CategoryRulesEngine.compile("UBER(?!EATS)"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @Timeout(5)
    void aStoredLegacyPatternStillMatchesButWithinABudget() {
        CategoryRulesEngine engine = new CategoryRulesEngine(List.of(
                new RuleDefinition("UBER(?!\\s?EATS)", Category.TRANSPORT, 10),
                new RuleDefinition("(a|aa)+(?=b)\\1", Category.HEALTH, 20)));
        assertThat(engine.categorize("UBER TRIP")).isEqualTo(Category.TRANSPORT);
        assertThat(engine.categorize("UBER EATS")).isEqualTo(Category.OTHER);
        long start = System.nanoTime();
        assertThat(CategoryRulesEngine.findWithin(Pattern.compile("(a|aa)+c"), "a".repeat(64), Duration.ofMillis(50)))
                .isFalse();
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(1));
    }
}
