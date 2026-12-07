package dev.luigrocha.finance.space;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The member must have at least {@link #level()} in one of the {@link #section()}s to call this handler (ADR 0011).
 * Checked by {@link PermissionInterceptor} after membership; insufficient permission is a 403 problem+json. Every
 * handler under {@code /api/v1/spaces/{spaceId}} carries this or {@link RequiresMembership} (ArchUnit).
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface RequiresPermission {

    /** Any one of these sections at {@link #level()} is enough. */
    Section[] section();

    AccessLevel level();
}
