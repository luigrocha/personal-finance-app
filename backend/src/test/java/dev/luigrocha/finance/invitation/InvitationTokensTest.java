package dev.luigrocha.finance.invitation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class InvitationTokensTest {

    @Test
    void tokensAre43UrlSafeCharactersAndUnique() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            String token = InvitationTokens.newToken();
            assertThat(token).hasSize(43).matches("[A-Za-z0-9_-]+");
            assertThat(InvitationTokens.wellFormed(token)).isTrue();
            assertThat(seen.add(token)).isTrue();
        }
    }

    @Test
    void hashIsHexSha256OfTheToken() {
        // SHA-256("abc"), FIPS 180-2 test vector
        assertThat(InvitationTokens.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(InvitationTokens.hash(InvitationTokens.newToken())).hasSize(64).matches("[0-9a-f]+");
    }

    @Test
    void rejectsMalformedTokens() {
        assertThat(InvitationTokens.wellFormed(null)).isFalse();
        assertThat(InvitationTokens.wellFormed("short")).isFalse();
        assertThat(InvitationTokens.wellFormed("a".repeat(42) + "=")).isFalse();
        assertThat(InvitationTokens.wellFormed("../" + "a".repeat(40))).isFalse();
    }

    @Test
    void masksEmails() {
        assertThat(InvitationTokens.mask("ana@example.com")).isEqualTo("a***@example.com");
        assertThat(InvitationTokens.mask("x@example.com")).isEqualTo("x***@example.com");
        assertThat(InvitationTokens.mask("nonsense")).isEqualTo("***");
    }
}
