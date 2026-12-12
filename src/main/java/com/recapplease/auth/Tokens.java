package com.recapplease.auth;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

/** Signs and checks our JWTs (HS256). The subject is who the user is; the role claim is what they may do. */
@Component
class Tokens {

    static final String ROLE_CLAIM = "role";
    static final String ISSUER = "recap-please";
    /** One festival night: long enough to finish a recap, short enough for a lost token. */
    static final Duration LIFETIME = Duration.ofHours(12);
    /** HS256 is only as strong as its key: 256 bits. */
    static final int MIN_SECRET_BYTES = 32;

    private static final Logger log = LoggerFactory.getLogger(Tokens.class);

    private final JwtEncoder encoder;
    private final JwtDecoder decoder;

    Tokens(AuthProperties properties) {
        SecretKey key = key(properties.jwtSecret());
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        NimbusJwtDecoder nimbus = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        nimbus.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));
        this.decoder = nimbus;
    }

    String issue(String subject, Role role) {
        return issue(subject, role, Instant.now());
    }

    String issue(String subject, Role role, Instant now) {
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer(ISSUER).subject(subject).claim(ROLE_CLAIM, role.name())
                .issuedAt(now).expiresAt(now.plus(LIFETIME)).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }

    /** A new identity for every guest, so that their recap is theirs too. */
    String issueForGuest() {
        return issue("guest-" + UUID.randomUUID(), Role.FAN);
    }

    JwtDecoder decoder() {
        return decoder;
    }

    private static SecretKey key(String secret) {
        byte[] bytes;
        if (secret == null || secret.isBlank()) {
            log.warn("JWT_SECRET is not set: using a random one, so everybody is logged out at restart");
            bytes = new byte[MIN_SECRET_BYTES];
            new SecureRandom().nextBytes(bytes);
        } else {
            bytes = secret.getBytes(StandardCharsets.UTF_8);
            if (bytes.length < MIN_SECRET_BYTES) {
                throw new IllegalStateException("JWT_SECRET must have at least " + MIN_SECRET_BYTES + " bytes");
            }
        }
        return new SecretKeySpec(bytes, "HmacSHA256");
    }
}
