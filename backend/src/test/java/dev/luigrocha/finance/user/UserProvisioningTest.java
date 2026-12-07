package dev.luigrocha.finance.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.luigrocha.finance.common.config.AppProperties;
import dev.luigrocha.finance.common.config.SecurityMode;
import dev.luigrocha.finance.common.money.CurrencyCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

class UserProvisioningTest {

    private static final Instant NOW = Instant.parse("2026-12-06T12:00:00Z");

    private final AppUserRepository users = mock(AppUserRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private UserProvisioning provisioning;

    @BeforeEach
    void setUp() {
        provisioning = new UserProvisioning(users, TestProps.of(SecurityMode.OAUTH), events,
                Clock.fixed(NOW, ZoneOffset.UTC), List.of(new AllowListSignUpPolicy(TestProps.of(SecurityMode.OAUTH))));
        when(users.save(any())).thenAnswer(inv -> {
            AppUser saved = inv.getArgument(0);
            if (saved.getId() == null) {
                ReflectionTestUtils.setField(saved, "id", 1001L);
            }
            return saved;
        });
    }

    @Test
    void existingGoogleAccountIsTheSameUserAndRefreshesTheProfile() {
        AppUser known = user(7L, "Ana Example", "ana@example.com");
        known.linkGoogle("sub-7");
        when(users.findByGoogleSub("sub-7")).thenReturn(Optional.of(known));

        Long id = provisioning.provisionGoogle(
                new LoginIdentity("sub-7", "ana@example.com", true, "Ana E.", "https://img.example/a.png"));

        assertThat(id).isEqualTo(7L);
        assertThat(known.getDisplayName()).isEqualTo("Ana E.");
        assertThat(known.getAvatarUrl()).isEqualTo("https://img.example/a.png");
        assertThat(known.getLastLoginAt()).isEqualTo(NOW);
        verify(events, never()).publishEvent(any());
    }

    @Test
    void ownerEmailIsLinkedToTheExistingDemoUser() {
        AppUser demo = user(1L, "Demo User", "demo@example.com");
        when(users.findByGoogleSub("sub-owner")).thenReturn(Optional.empty());
        when(users.findById(1L)).thenReturn(Optional.of(demo));

        Long id = provisioning.provisionGoogle(
                new LoginIdentity("sub-owner", "Owner@Example.com", true, "Owner Example", null));

        assertThat(id).isEqualTo(1L);
        assertThat(demo.getGoogleSub()).isEqualTo("sub-owner");
        assertThat(demo.getEmail()).isEqualTo("Owner@Example.com");
        assertThat(demo.getLastLoginAt()).isEqualTo(NOW);
        verify(events, never()).publishEvent(any());
    }

    @Test
    void ownerEmailNotVerifiedByGoogleIsNotLinked() {
        when(users.findByGoogleSub("sub-x")).thenReturn(Optional.empty());

        Long id = provisioning.provisionGoogle(new LoginIdentity("sub-x", TestProps.OWNER, false, "Someone", null));

        assertThat(id).isEqualTo(1001L);
        verify(users, never()).findById(any());
        verify(events).publishEvent(new UserSignedUp(1001L));
    }

    @Test
    void demoUserAlreadyLinkedToAnotherGoogleAccountIsNotTakenOver() {
        AppUser demo = user(1L, "Demo User", "demo@example.com");
        demo.linkGoogle("sub-original");
        when(users.findByGoogleSub("sub-other")).thenReturn(Optional.empty());
        when(users.findById(1L)).thenReturn(Optional.of(demo));

        Long id = provisioning.provisionGoogle(new LoginIdentity("sub-other", TestProps.OWNER, true, null, null));

        assertThat(id).isEqualTo(1001L);
        assertThat(demo.getGoogleSub()).isEqualTo("sub-original");
    }

    @Test
    void newGoogleAccountCreatesAUserAndPublishesUserSignedUp() {
        when(users.findByGoogleSub("sub-new")).thenReturn(Optional.empty());

        Long id = provisioning.provisionGoogle(
                new LoginIdentity("sub-new", "bruno@example.com", true, "Bruno Example", "https://img.example/b.png"));

        assertThat(id).isEqualTo(1001L);
        ArgumentCaptor<AppUser> saved = ArgumentCaptor.forClass(AppUser.class);
        verify(users, org.mockito.Mockito.atLeastOnce()).save(saved.capture());
        AppUser created = saved.getValue();
        assertThat(created.getGoogleSub()).isEqualTo("sub-new");
        assertThat(created.getName()).isEqualTo("Bruno Example");
        assertThat(created.getEmail()).isEqualTo("bruno@example.com");
        assertThat(created.getBaseCurrency()).isEqualTo(CurrencyCode.BRL);
        assertThat(created.getLastLoginAt()).isEqualTo(NOW);
        verify(events).publishEvent(new UserSignedUp(1001L));
    }

    @Test
    void anAllowListRefusesStrangersButNotExistingUsersTheOwnerOrAnotherPolicy() {
        AppProperties props = TestProps.of(SecurityMode.OAUTH, List.of("ana@example.com", "@family.example"));
        SignUpPolicy invited = (email, verified) -> "invited@elsewhere.example".equals(email);
        UserProvisioning restricted = new UserProvisioning(users, props, events, Clock.fixed(NOW, ZoneOffset.UTC),
                List.of(new AllowListSignUpPolicy(props), invited));
        when(users.findByGoogleSub(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> restricted.provisionGoogle(
                new LoginIdentity("sub-s", "stranger@example.com", true, null, null)))
                .isInstanceOf(SignUpNotAllowedException.class);
        assertThatThrownBy(() -> restricted.provisionGoogle( // listed, but not verified by Google
                new LoginIdentity("sub-u", "ana@example.com", false, null, null)))
                .isInstanceOf(SignUpNotAllowedException.class);
        assertThat(restricted.provisionGoogle(new LoginIdentity("sub-a", "Ana@Example.com", true, null, null)))
                .isEqualTo(1001L);
        assertThat(restricted.provisionGoogle(new LoginIdentity("sub-f", "bea@family.example", true, null, null)))
                .isEqualTo(1001L);
        assertThat(restricted.provisionGoogle(new LoginIdentity("sub-i", "invited@elsewhere.example", true, null,
                null))).isEqualTo(1001L);

        AppUser known = user(7L, "Known", "known@example.com");
        known.linkGoogle("sub-7");
        when(users.findByGoogleSub("sub-7")).thenReturn(Optional.of(known));
        assertThat(restricted.provisionGoogle(new LoginIdentity("sub-7", "known@example.com", true, null, null)))
                .isEqualTo(7L);
        AppUser demo = user(1L, "Demo User", "demo@example.com");
        when(users.findById(1L)).thenReturn(Optional.of(demo));
        assertThat(restricted.provisionGoogle(new LoginIdentity("sub-o", TestProps.OWNER, true, null, null)))
                .isEqualTo(1L);
    }

    @Test
    void devLoginReusesTheUserWithThatEmailOrCreatesOne() {
        AppUser demo = user(1L, "Demo User", "demo@example.com");
        when(users.findFirstByEmailIgnoreCaseOrderByIdAsc("demo@example.com")).thenReturn(Optional.of(demo));
        when(users.findFirstByEmailIgnoreCaseOrderByIdAsc("new@example.com")).thenReturn(Optional.empty());

        assertThat(provisioning.provisionDevLogin(" demo@example.com ")).isEqualTo(1L);
        verify(events, never()).publishEvent(any());

        assertThat(provisioning.provisionDevLogin("new@example.com")).isEqualTo(1001L);
        verify(events).publishEvent(new UserSignedUp(1001L));
    }


    private static AppUser user(Long id, String name, String email) {
        AppUser user = AppUser.signUp(email, name, CurrencyCode.BRL);
        ReflectionTestUtils.setField(user, "id", id);
        ReflectionTestUtils.setField(user, "displayName", null);
        return user;
    }
}
