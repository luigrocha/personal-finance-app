package dev.luigrocha.finance.invitation;

import dev.luigrocha.finance.space.AccountScope;
import dev.luigrocha.finance.space.SpaceRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Invite someone to the current space.
 *
 * @param accountScope ALL (default) or SELECTED, with {@code accountIds}
 */
public record CreateInvitationRequest(@NotBlank @Email @Size(max = 254) String email, @NotNull SpaceRole role,
                                      AccountScope accountScope, List<Long> accountIds) {
}
