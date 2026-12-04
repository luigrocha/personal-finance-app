package dev.luigrocha.finance.category;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Immutable, thread-safe regex rules engine.
 *
 * <p>Rules are evaluated by descending priority (ties: insertion order); the first rule whose pattern is
 * found in the description wins. Matching is case-insensitive and accent-insensitive
 * ("PÃO DE AÇÚCAR" matches {@code PAO DE ACUCAR}). Unmatched descriptions fall back to {@link Category#OTHER}.
 */
public final class CategoryRulesEngine {

    private final List<CompiledRule> rules;

    public CategoryRulesEngine(List<RuleDefinition> definitions) {
        this.rules = definitions.stream()
                .sorted(Comparator.comparingInt(RuleDefinition::priority).reversed())
                .map(d -> new CompiledRule(compile(d.pattern()), d.category()))
                .toList();
    }

    public Category categorize(String description) {
        if (description == null || description.isBlank()) {
            return Category.OTHER;
        }
        String normalized = normalize(description);
        return rules.stream()
                .filter(r -> r.pattern().matcher(normalized).find())
                .map(CompiledRule::category)
                .findFirst()
                .orElse(Category.OTHER);
    }

    public int size() {
        return rules.size();
    }

    /** Validates and compiles a user-supplied pattern; throws {@link IllegalArgumentException} if invalid. */
    public static Pattern compile(String regex) {
        try {
            return Pattern.compile(normalize(regex), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        } catch (PatternSyntaxException ex) {
            throw new IllegalArgumentException("Invalid regex pattern: " + ex.getDescription(), ex);
        }
    }

    /** Strips diacritics only; case is handled by the pattern flags (upper-casing would corrupt {@code \b}). */
    static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
    }

    /** Engine input, decoupled from JPA so the engine can be unit-tested in isolation. */
    public record RuleDefinition(String pattern, Category category, int priority) {

        public static RuleDefinition of(CategoryRule rule) {
            return new RuleDefinition(rule.getPattern(), rule.getCategory(), rule.getPriority());
        }
    }

    private record CompiledRule(Pattern pattern, Category category) {
    }
}
