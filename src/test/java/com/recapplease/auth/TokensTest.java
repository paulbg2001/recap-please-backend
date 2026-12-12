package com.recapplease.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtException;

class TokensTest {

    static final String SECRET = "a-test-secret-of-at-least-32-bytes!";

    @Test
    void readsBackItsOwnTokens() {
        Tokens tokens = with(SECRET);
        var token = tokens.decoder().decode(tokens.issue("demo-alex", Role.FAN));
        assertThat(token.getSubject()).isEqualTo("demo-alex");
        assertThat(token.getClaimAsString("role")).isEqualTo("FAN");
        // Another instance with the same secret accepts it, for example after a restart
        assertThat(with(SECRET).decoder().decode(tokens.issue("demo-alex", Role.FAN))).isNotNull();
    }

    @Test
    void rejectsExpiredAndForeignTokens() {
        Tokens tokens = with(SECRET);
        String expired = tokens.issue("demo-alex", Role.FAN, Instant.now().minus(Tokens.LIFETIME).minus(Duration.ofHours(1)));
        assertThatThrownBy(() -> tokens.decoder().decode(expired)).isInstanceOf(JwtException.class);

        String foreign = with("another-secret-of-at-least-32-bytes").issue("demo-alex", Role.ORGANIZER);
        assertThatThrownBy(() -> tokens.decoder().decode(foreign)).isInstanceOf(JwtException.class);
    }

    @Test
    void withoutASecretEveryInstanceHasItsOwn() {
        String token = with("").issue("demo-alex", Role.FAN);
        assertThatThrownBy(() -> with(null).decoder().decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void refusesAWeakSecret() {
        assertThatThrownBy(() -> with("short")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void everyGuestIsSomeoneElse() {
        Tokens tokens = with(SECRET);
        assertThat(tokens.decoder().decode(tokens.issueForGuest()).getSubject())
                .startsWith("guest-")
                .isNotEqualTo(tokens.decoder().decode(tokens.issueForGuest()).getSubject());
    }

    private static Tokens with(String secret) {
        return new Tokens(new AuthProperties(secret, "organizer", "", "demo"));
    }
}
