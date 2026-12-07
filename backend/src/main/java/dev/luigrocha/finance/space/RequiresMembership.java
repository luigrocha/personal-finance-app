package dev.luigrocha.finance.space;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Being a member of the space is enough to reach this handler; the service applies any finer rule itself (e.g. only
 * an owner deletes the space, anyone may leave it). Use {@link RequiresPermission} for anything section-based.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface RequiresMembership {

    /** Why membership alone is enough (documentation for reviewers). */
    String value();
}
