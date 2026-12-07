package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.config.AppProperties;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Turns a login into an app user (ADR 0009).
 *
 * <ol>
 *   <li>A user already linked to the Google account ({@code google_sub}) is that user.
 *   <li>Otherwise, if the verified email is {@code app.bootstrap.owner-email}, the Google account is linked to the
 *       existing user {@code app.demo-user-id}: the owner keeps the data he had before login existed.
 *   <li>Otherwise a new user is created and {@link UserSignedUp} is published, if a {@link SignUpPolicy} allows it
 *       ({@link SignUpNotAllowedException} otherwise).
 * </ol>
 * Name, avatar and last login are refreshed on every login.
 */
@Service
public class UserProvisioning {

    private static final Logger log = LoggerFactory.getLogger(UserProvisioning.class);

    private final AppUserRepository users;
    private final AppProperties props;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final List<SignUpPolicy> signUpPolicies;

    public UserProvisioning(AppUserRepository users, AppProperties props, ApplicationEventPublisher events,
                            Clock clock, List<SignUpPolicy> signUpPolicies) {
        this.users = users;
        this.props = props;
        this.events = events;
        this.clock = clock;
        this.signUpPolicies = List.copyOf(signUpPolicies);
    }

    /** Google login: returns the app user id. */
    @Transactional
    public Long provisionGoogle(LoginIdentity identity) {
        if (identity.subject() == null || identity.subject().isBlank()) {
            throw new IllegalArgumentException("OIDC subject is required");
        }
        AppUser user = users.findByGoogleSub(identity.subject())
                .or(() -> linkOwner(identity))
                .orElseGet(() -> signUp(identity));
        if (user.getGoogleSub() == null) {
            user.linkGoogle(identity.subject());
        }
        return login(user, identity);
    }

    /** Dev login (no password, local only): the user with that email, or a new one. */
    @Transactional
    public Long provisionDevLogin(String email) {
        LoginIdentity identity = new LoginIdentity(null, email.trim(), true, null, null);
        AppUser user = users.findFirstByEmailIgnoreCaseOrderByIdAsc(identity.email())
                .or(() -> linkOwner(identity))
                .orElseGet(() -> signUp(identity));
        return login(user, identity);
    }

    private Optional<AppUser> linkOwner(LoginIdentity identity) {
        String owner = props.bootstrap().ownerEmail();
        if (owner == null || owner.isBlank() || !identity.emailVerified()
                || !owner.trim().equalsIgnoreCase(identity.email())) {
            return Optional.empty();
        }
        return users.findById(props.demoUserId())
                .filter(existing -> existing.getGoogleSub() == null)
                .map(existing -> {
                    log.info("Linking the owner's login to existing user {}", existing.getId());
                    return existing;
                });
    }

    private AppUser signUp(LoginIdentity identity) {
        if (signUpPolicies.stream().noneMatch(p -> p.isAllowed(identity.email(), identity.emailVerified()))) {
            log.info("Sign-up refused by app.security.allowed-emails / sign-up policies");
            throw new SignUpNotAllowedException();
        }
        AppUser user = users.save(AppUser.signUp(identity.email(), identity.displayName(), CurrencyCode.BRL));
        events.publishEvent(new UserSignedUp(user.getId()));
        return user;
    }

    private Long login(AppUser user, LoginIdentity identity) {
        user.recordLogin(identity.email(), identity.displayName(), identity.avatarUrl(), clock.instant());
        return users.save(user).getId();
    }
}
