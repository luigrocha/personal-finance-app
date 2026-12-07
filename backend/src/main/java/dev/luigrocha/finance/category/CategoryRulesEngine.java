package dev.luigrocha.finance.category;

import java.text.Normalizer;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.PatternSyntaxException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Immutable, thread-safe regex rules engine.
 *
 * <p>Rules are evaluated by descending priority (ties: insertion order); the first rule whose pattern is
 * found in the description wins. Matching is case-insensitive and accent-insensitive
 * ("PÃO DE AÇÚCAR" matches {@code PAO DE ACUCAR}). Unmatched descriptions fall back to {@link Category#OTHER}.
 *
 * <p>Patterns are user input, so they run on <a href="https://github.com/google/re2j">RE2/J</a>, whose matching time
 * is linear in the input: no pattern can hang an import with catastrophic backtracking (security review #7). New
 * rules must compile with RE2/J and be at most {@value #MAX_PATTERN_LENGTH} characters. A rule stored before this
 * change that uses a feature RE2/J lacks (look-around, back-references) still runs on {@code java.util.regex}, but
 * with a time budget per description ({@link #LEGACY_BUDGET}): over it the rule simply does not match.
 */
public final class CategoryRulesEngine {

    /** Longest pattern a user may save (rules learned from a description are quoted literals, see the service). */
    public static final int MAX_PATTERN_LENGTH = 200;

    static final Duration LEGACY_BUDGET = Duration.ofMillis(50);

    private static final Logger log = LoggerFactory.getLogger(CategoryRulesEngine.class);

    private final List<CompiledRule> rules;

    public CategoryRulesEngine(List<RuleDefinition> definitions) {
        this.rules = definitions.stream()
                .sorted(Comparator.comparingInt(RuleDefinition::priority).reversed())
                .map(d -> new CompiledRule(matcher(d.pattern()), d.category()))
                .toList();
    }

    public Category categorize(String description) {
        if (description == null || description.isBlank()) {
            return Category.OTHER;
        }
        String normalized = normalize(description);
        return rules.stream()
                .filter(r -> r.matches().test(normalized))
                .map(CompiledRule::category)
                .findFirst()
                .orElse(Category.OTHER);
    }

    public int size() {
        return rules.size();
    }

    /**
     * Validates and compiles a user-supplied pattern with RE2/J; throws {@link IllegalArgumentException} if it is
     * invalid, uses a feature RE2/J does not support, or is too long.
     */
    public static com.google.re2j.Pattern compile(String regex) {
        if (regex == null || regex.isBlank()) {
            throw new IllegalArgumentException("Pattern must not be blank");
        }
        if (regex.length() > MAX_PATTERN_LENGTH) {
            throw new IllegalArgumentException("Pattern is longer than " + MAX_PATTERN_LENGTH + " characters");
        }
        return re2(regex);
    }

    private static com.google.re2j.Pattern re2(String regex) {
        try {
            return com.google.re2j.Pattern.compile(normalize(regex), com.google.re2j.Pattern.CASE_INSENSITIVE);
        } catch (com.google.re2j.PatternSyntaxException ex) {
            throw new IllegalArgumentException("Invalid regex pattern (RE2 syntax: no look-around or "
                    + "back-references): " + ex.getDescription(), ex);
        }
    }

    /** A stored rule: RE2/J when possible, otherwise the old engine with a time budget. Invalid → never matches. */
    private static Predicate<String> matcher(String regex) {
        try {
            com.google.re2j.Pattern pattern = re2(regex);
            return s -> pattern.matcher(s).find();
        } catch (IllegalArgumentException notRe2) {
            try {
                java.util.regex.Pattern legacy = java.util.regex.Pattern.compile(normalize(regex),
                        java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.UNICODE_CASE);
                log.warn("Category rule '{}' is not RE2-compatible; it runs with a {} ms budget per description",
                        regex, LEGACY_BUDGET.toMillis());
                return s -> findWithin(legacy, s, LEGACY_BUDGET);
            } catch (PatternSyntaxException invalid) {
                log.warn("Ignoring invalid category rule '{}': {}", regex, invalid.getDescription());
                return s -> false;
            }
        }
    }

    static boolean findWithin(java.util.regex.Pattern pattern, String input, Duration budget) {
        try {
            return pattern.matcher(new DeadlineCharSequence(input, System.nanoTime() + budget.toNanos())).find();
        } catch (DeadlineCharSequence.Expired ex) {
            return false;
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

    private record CompiledRule(Predicate<String> matches, Category category) {
    }

    /** A {@link CharSequence} that aborts the regex engine (which reads it char by char) once a deadline passes. */
    private record DeadlineCharSequence(CharSequence text, long deadlineNanos) implements CharSequence {

        static final class Expired extends RuntimeException {
            Expired() {
                super("regex time budget exceeded", null, false, false);
            }
        }

        @Override
        public char charAt(int index) {
            if (System.nanoTime() > deadlineNanos) {
                throw new Expired();
            }
            return text.charAt(index);
        }

        @Override
        public int length() {
            return text.length();
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            return new DeadlineCharSequence(text.subSequence(start, end), deadlineNanos);
        }

        @Override
        public String toString() {
            return text.toString();
        }
    }
}
