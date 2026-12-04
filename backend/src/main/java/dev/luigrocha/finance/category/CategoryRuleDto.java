package dev.luigrocha.finance.category;

public record CategoryRuleDto(Long id, String pattern, Category category, int priority) {

    static CategoryRuleDto from(CategoryRule r) {
        return new CategoryRuleDto(r.getId(), r.getPattern(), r.getCategory(), r.getPriority());
    }
}
