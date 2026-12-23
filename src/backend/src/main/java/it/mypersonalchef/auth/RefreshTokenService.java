package it.mypersonalchef.auth;

import it.mypersonalchef.config.AppProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

/**
 * Opaque refresh tokens with rotation. Only the SHA-256 of the token is persisted. Reusing a token
 * that was already rotated revokes its whole family (theft detection).
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final int TOKEN_BYTES = 32;
    private static final int MAX_USER_AGENT = 255;

    /** A freshly issued raw token plus the user it belongs to. */
    public record Issued(String rawToken, Duration ttl) {
    }

    /** Result of a successful rotation. */
    public record Rotated(String userId, Issued issued) {
    }

    private final RefreshTokenRepository repository;
    private final MongoTemplate mongo;
    private final Duration ttl;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository repository, MongoTemplate mongo, AppProperties props) {
        this.repository = repository;
        this.mongo = mongo;
        this.ttl = props.security().refresh().ttl();
    }

    /** Starts a new family (new login). */
    public Issued issueNewFamily(String userId, String userAgent) {
        return issue(userId, UUID.randomUUID().toString(), userAgent);
    }

    /**
     * Atomically consumes the presented token and issues its successor in the same family.
     *
     * @throws InvalidRefreshTokenException if unknown, expired, revoked or reused
     */
    public Rotated rotate(String rawToken, String userAgent) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new InvalidRefreshTokenException();
        }
        String hash = hash(rawToken);
        Instant now = Instant.now();

        // Atomic claim: only one concurrent request can flip revokedAt from null.
        Query claimable = Query.query(Criteria.where("tokenHash").is(hash)
                .and("revokedAt").is(null)
                .and("expiresAt").gt(now));
        RefreshToken consumed = mongo.findAndModify(claimable, new Update().set("revokedAt", now),
                FindAndModifyOptions.options().returnNew(false), RefreshToken.class);

        if (consumed == null) {
            repository.findByTokenHash(hash).ifPresent(existing -> {
                if (existing.getRevokedAt() != null) {
                    log.warn("Refresh token reuse detected for user {}: revoking family", existing.getUserId());
                    revokeFamily(existing.getFamily());
                }
            });
            throw new InvalidRefreshTokenException();
        }
        return new Rotated(consumed.getUserId(), issue(consumed.getUserId(), consumed.getFamily(), userAgent));
    }

    /** Revokes the whole family of the presented token (logout). Unknown tokens are ignored. */
    public void revoke(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        repository.findByTokenHash(hash(rawToken)).ifPresent(t -> revokeFamily(t.getFamily()));
    }

    public void revokeFamily(String family) {
        mongo.updateMulti(
                Query.query(Criteria.where("family").is(family).and("revokedAt").is(null)),
                new Update().set("revokedAt", Instant.now()),
                RefreshToken.class);
    }

    private Issued issue(String userId, String family, String userAgent) {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        RefreshToken token = new RefreshToken();
        token.setUserId(userId);
        token.setFamily(family);
        token.setTokenHash(hash(raw));
        token.setExpiresAt(Instant.now().plus(ttl));
        if (userAgent != null) {
            token.setUserAgent(userAgent.length() > MAX_USER_AGENT ? userAgent.substring(0, MAX_USER_AGENT) : userAgent);
        }
        repository.save(token);
        return new Issued(raw, ttl);
    }

    static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
