package dev.luigrocha.finance.category;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Runs the Flyway-seeded rules (V2, moved to the first user's personal space by V9) against realistic Brazilian /
 * Ecuadorian descriptions.
 */
@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(CategorizationService.class)
class SeededCategoryRulesTest {

    @Autowired
    private CategorizationService categorization;

    @Autowired
    private CategoryRuleRepository repository;

    /** V9 backfill: the personal space of user 1, the first space created. */
    private static final Long SPACE = 1L;

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource({
        "AMAZON MARKETPLACE, ONLINE_SHOPPING",
        "MERCADOLIVRE*LOJA, ONLINE_SHOPPING",
        "TEMU.COM, ONLINE_SHOPPING",
        "UBER *TRIP, TRANSPORT",
        "99APP *CORRIDA, TRANSPORT",
        "IFOOD *RESTAURANTE SABOR, DINING_OUT",
        "BAR DO EXEMPLO, DINING_OUT",
        "NETFLIX.COM, SUBSCRIPTIONS",
        "VIVO FIBRA, SUBSCRIPTIONS",
        "SUPERMERCADO ZONA SUL, GROCERIES",
        "PÃO DE AÇÚCAR 123, GROCERIES",
        "SACOLAO DAS FRUTAS, GROCERIES",
        "DROGASIL 2345, HEALTH",
        "FARMACIA CENTRAL, HEALTH",
        "C&A MODAS, CLOTHING",
        "RENNER SHOPPING, CLOTHING",
        "LIGHT SERVICOS DE ELETRICIDADE, UTILITIES",
        "NATURGY GAS, UTILITIES",
        "LATAM AIRLINES, TRAVEL",
        "GOL LINHAS, TRAVEL",
        "AIRBNB * HMXYZ, TRAVEL",
        "JUROS DE ROTATIVO, FEES_INTEREST",
        "GOLDEN PADARIA, OTHER",
        "LOJA SEM REGRA, OTHER"
    })
    void categorizesKnownMerchants(String description, Category expected) {
        assertThat(categorization.categorize(SPACE, description)).isEqualTo(expected);
    }

    @Test
    void newRulesAreAppliedAfterInvalidation() {
        assertThat(categorization.categorize(SPACE, "ACADEMIA FIT DEMO")).isEqualTo(Category.OTHER);
        repository.save(new CategoryRule(SPACE, "ACADEMIA", Category.HEALTH, 60));
        categorization.invalidate(SPACE);
        assertThat(categorization.categorize(SPACE, "ACADEMIA FIT DEMO")).isEqualTo(Category.HEALTH);
    }

    @Test
    void defaultRulesForNewSpacesAreTheV2Rules() {
        assertThat(repository.findBySpaceIdOrderByPriorityDescIdAsc(SPACE))
                .extracting(r -> new CategoryRulesEngine.RuleDefinition(r.getPattern(), r.getCategory(), r.getPriority()))
                .containsExactlyElementsOf(DefaultCategoryRules.RULES);
    }

    @Test
    void rulesOfAnotherSpaceDoNotApply() {
        assertThat(categorization.categorize(999L, "NETFLIX.COM")).isEqualTo(Category.OTHER);
    }
}
