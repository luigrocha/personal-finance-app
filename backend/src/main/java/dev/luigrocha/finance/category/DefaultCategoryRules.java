package dev.luigrocha.finance.category;

import dev.luigrocha.finance.category.CategoryRulesEngine.RuleDefinition;
import java.util.List;

/**
 * Rules every new space starts with: the same list Flyway V2 seeded before spaces existed (checked by
 * {@code SeededCategoryRulesTest}). Each space then owns and grows its own copy.
 */
final class DefaultCategoryRules {

    static final List<RuleDefinition> RULES = List.of(
            new RuleDefinition("\\b(JUROS|IOF|ANUIDADE|MULTA|ENCARGOS|INTERES|COMISION)\\b", Category.FEES_INTEREST,
                    100),
            new RuleDefinition("AMAZON|SHOPEE|MERCADO\\s?LIVRE|MERCADOLIVRE|TIKTOK|TEMU|ALIEXPRESS|SHEIN",
                    Category.ONLINE_SHOPPING, 50),
            new RuleDefinition("\\bUBER\\b|99APP|\\b99\\s?POP\\b|CABIFY", Category.TRANSPORT, 50),
            new RuleDefinition("IFOOD|RESTAURANTE|\\bBAR\\b|LANCHONETE|PIZZARIA|BURGER|CAFETERIA",
                    Category.DINING_OUT, 50),
            new RuleDefinition("NETFLIX|SPOTIFY|\\bVIVO\\b|\\bCLARO\\b|DISNEY|HBO|YOUTUBE|APPLE\\.COM|GOOGLE\\s?ONE",
                    Category.SUBSCRIPTIONS, 50),
            new RuleDefinition(
                    "SUPERMERCADO|HORTIFRUTI|SACOLAO|PAO DE ACUCAR|CARREFOUR|ZONA SUL|SUPERMAXI|MEGAMAXI",
                    Category.GROCERIES, 50),
            new RuleDefinition("DROGARIA|DROGASIL|FARMACIA|PACHECO|RAIA|FYBECA", Category.HEALTH, 50),
            new RuleDefinition("\\bC&A\\b|RENNER|\\bZARA\\b|RIACHUELO|HERING|CENTAURO", Category.CLOTHING, 50),
            new RuleDefinition("\\bLIGHT\\b|NATURGY|CEDAE|EMPRESA ELECTRICA", Category.UTILITIES, 50),
            new RuleDefinition("LATAM|\\bGOL\\b|\\bAZUL\\b|AIRBNB|BOOKING|AVIANCA|HOTEL", Category.TRAVEL, 50),
            new RuleDefinition("UDEMY|COURSERA|ALURA|LIVRARIA", Category.EDUCATION, 40),
            new RuleDefinition("BARBEARIA|SALAO|BOTICARIO|NATURA", Category.PERSONAL_CARE, 40));

    private DefaultCategoryRules() {
    }
}
