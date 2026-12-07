package dev.luigrocha.finance.user;

import dev.luigrocha.finance.common.money.CurrencyCode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "app_user")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String email;

    @Enumerated(EnumType.STRING)
    @Column(name = "base_currency", nullable = false)
    private CurrencyCode baseCurrency;

    /** Stable Google account id (OIDC {@code sub}); null until the user logs in with Google. */
    @Column(name = "google_sub", unique = true)
    private String googleSub;

    @Column(name = "display_name")
    private String displayName;

    @Column(name = "avatar_url")
    private String avatarUrl;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    protected AppUser() {
    }

    /** A user created by their first login. */
    static AppUser signUp(String email, String displayName, CurrencyCode baseCurrency) {
        AppUser user = new AppUser();
        user.email = email;
        user.name = displayName == null || displayName.isBlank() ? email : displayName;
        user.displayName = displayName;
        user.baseCurrency = baseCurrency;
        return user;
    }

    void linkGoogle(String sub) {
        this.googleSub = sub;
    }

    void recordLogin(String email, String displayName, String avatarUrl, Instant at) {
        if (email != null) {
            this.email = email;
        }
        if (displayName != null && !displayName.isBlank()) {
            this.displayName = displayName;
        }
        if (avatarUrl != null) {
            this.avatarUrl = avatarUrl;
        }
        this.lastLoginAt = at;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public CurrencyCode getBaseCurrency() {
        return baseCurrency;
    }

    public String getGoogleSub() {
        return googleSub;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }
}
