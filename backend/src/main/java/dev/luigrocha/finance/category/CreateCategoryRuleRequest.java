package dev.luigrocha.finance.category;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateCategoryRuleRequest(
        @NotBlank @Size(max = CategoryRulesEngine.MAX_PATTERN_LENGTH) String pattern,
        @NotNull Category category,
        @NotNull @Min(0) @Max(1000) Integer priority) {
}
