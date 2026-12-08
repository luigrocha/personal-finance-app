package dev.luigrocha.finance.category;

import dev.luigrocha.finance.common.error.BadRequestException;
import dev.luigrocha.finance.common.error.NotFoundException;
import dev.luigrocha.finance.space.CurrentSpace;
import dev.luigrocha.finance.space.SpaceCreated;
import dev.luigrocha.finance.space.SpaceDeleting;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Categorization rules of the current space. */
@Service
public class CategoryRuleService {

    private final CategoryRuleRepository repository;
    private final CategorizationService categorization;
    private final CurrentSpace currentSpace;

    public CategoryRuleService(CategoryRuleRepository repository, CategorizationService categorization,
                               CurrentSpace currentSpace) {
        this.repository = repository;
        this.categorization = categorization;
        this.currentSpace = currentSpace;
    }

    @Transactional(readOnly = true)
    public List<CategoryRuleDto> list() {
        return repository.findBySpaceIdOrderByPriorityDescIdAsc(currentSpace.id()).stream()
                .map(CategoryRuleDto::from).toList();
    }

    /**
     * A user-written rule: must compile with RE2/J (linear-time matching) and be at most
     * {@value CategoryRulesEngine#MAX_PATTERN_LENGTH} characters, else 400 (security review #7).
     */
    @Transactional
    public CategoryRuleDto create(CreateCategoryRuleRequest request) {
        String pattern = request.pattern() == null ? null : request.pattern().trim();
        try {
            CategoryRulesEngine.compile(pattern);
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException(ex.getMessage());
        }
        return save(pattern, request.category(), request.priority());
    }

    /**
     * A rule learned from a transaction description ("always categorize this one like this"): the description is
     * matched literally ({@code \Q…\E}), so it is safe at any length a description can have.
     */
    @Transactional
    public CategoryRuleDto learnLiteral(String description, Category category, int priority) {
        return save(Pattern.quote(description.trim()), category, priority);
    }

    /** Removes a rule of the current space (404 for another space's id); later imports stop using it. */
    @Transactional
    public void delete(Long id) {
        Long spaceId = currentSpace.id();
        CategoryRule rule = repository.findByIdAndSpaceId(id, spaceId).orElseThrow(() -> new NotFoundException("Category rule", id));
        repository.delete(rule);
        categorization.invalidate(spaceId);
    }

    private CategoryRuleDto save(String pattern, Category category, int priority) {
        Long spaceId = currentSpace.id();
        CategoryRule saved = repository.save(new CategoryRule(spaceId, pattern, category, priority));
        categorization.invalidate(spaceId);
        return CategoryRuleDto.from(saved);
    }

    /** A new space starts with its own copy of the default rules. */
    @EventListener
    @Transactional
    public void onSpaceCreated(SpaceCreated event) {
        if (repository.countBySpaceId(event.spaceId()) > 0) {
            return;
        }
        repository.saveAll(DefaultCategoryRules.RULES.stream()
                .map(r -> new CategoryRule(event.spaceId(), r.pattern(), r.category(), r.priority()))
                .toList());
        categorization.invalidate(event.spaceId());
    }

    @EventListener
    @Order(SpaceDeleting.LEAVES)
    @Transactional
    public void onSpaceDeleting(SpaceDeleting event) {
        repository.deleteBySpaceId(event.spaceId());
        categorization.invalidate(event.spaceId());
    }
}
