package it.mypersonalchef.auth;

import it.mypersonalchef.config.AppProperties;
import it.mypersonalchef.user.User;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

/**
 * Failed-login bookkeeping done with atomic single-document updates, never read-modify-save.
 * An attempt is reserved atomically BEFORE the (slow) password comparison, so parallel requests cannot all
 * read the same "not locked" state: at most {@code maxFailedAttempts} attempts per window reach bcrypt.
 */
@Service
public class LoginAttemptService {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptService.class);

    /**
     * Outcome of {@link #reserveAttempt}. When {@code allowed} the caller may compare the password;
     * otherwise it must answer 429 after {@code retryAfter} without comparing anything.
     */
    public record Reservation(boolean allowed, int attempt, Duration retryAfter) {
        static Reservation allowed(int attempt) {
            return new Reservation(true, attempt, null);
        }

        static Reservation denied(Duration retryAfter) {
            return new Reservation(false, 0, retryAfter.compareTo(Duration.ofSeconds(1)) < 0
                    ? Duration.ofSeconds(1) : retryAfter);
        }
    }

    private final MongoTemplate mongo;
    private final AppProperties.Login config;

    public LoginAttemptService(MongoTemplate mongo, AppProperties props) {
        this.mongo = mongo;
        this.config = props.security().login();
    }

    private static Criteria notLocked(Instant now) {
        return new Criteria().orOperator(
                Criteria.where("lockedUntil").is(null),
                Criteria.where("lockedUntil").lte(now));
    }

    /** Atomically reserves one attempt; denied when the account is locked or the window quota is exhausted. */
    public Reservation reserveAttempt(String userId) {
        Instant now = Instant.now();
        Query byId = Query.query(Criteria.where("_id").is(userId));

        // 1. Start a new window if there is none or it expired (only one concurrent caller matches).
        Query windowExpired = Query.query(new Criteria().andOperator(
                Criteria.where("_id").is(userId),
                notLocked(now),
                new Criteria().orOperator(
                        Criteria.where("firstFailedLoginAt").is(null),
                        Criteria.where("firstFailedLoginAt").lt(now.minus(config.window())))));
        mongo.updateFirst(windowExpired, new Update()
                .set("firstFailedLoginAt", now)
                .set("failedLoginAttempts", 0)
                .inc("version", 1)
                .currentDate("updatedAt"), User.class);

        // 2. Atomic increment on a not-locked account; the returned value is unique per concurrent caller.
        Query notLockedById = Query.query(new Criteria().andOperator(Criteria.where("_id").is(userId), notLocked(now)));
        User updated = mongo.findAndModify(notLockedById,
                new Update().inc("failedLoginAttempts", 1).inc("version", 1).currentDate("updatedAt"),
                FindAndModifyOptions.options().returnNew(true), User.class);

        if (updated == null) { // locked (or the user vanished): report the remaining lock time
            User current = mongo.findOne(byId, User.class);
            Instant until = current == null ? null : current.getLockedUntil();
            return Reservation.denied(until == null ? Duration.ofSeconds(1) : Duration.between(now, until));
        }
        int attempt = updated.getFailedLoginAttempts();
        if (attempt > config.maxFailedAttempts()) {
            // Quota used up by attempts still in flight; the account gets locked when they fail.
            Instant windowStart = updated.getFirstFailedLoginAt() == null ? now : updated.getFirstFailedLoginAt();
            return Reservation.denied(Duration.between(now, windowStart.plus(config.window())));
        }
        return Reservation.allowed(attempt);
    }

    /**
     * Called after a wrong password for a reserved attempt; the attempt that took the last slot of the
     * quota locks the account and restarts the counter.
     */
    public void recordFailure(String userId, int reservedAttempt) {
        if (reservedAttempt < config.maxFailedAttempts()) {
            return; // already counted by the reservation
        }
        Instant now = Instant.now();
        var result = mongo.updateFirst(
                Query.query(new Criteria().andOperator(Criteria.where("_id").is(userId), notLocked(now))),
                new Update()
                        .set("lockedUntil", now.plus(config.lockDuration()))
                        .set("failedLoginAttempts", 0)
                        .set("firstFailedLoginAt", null)
                        .inc("version", 1)
                        .currentDate("updatedAt"), User.class);
        if (result.getModifiedCount() > 0) {
            log.warn("Account locked after repeated failed logins: userId={}", userId);
        }
    }

    /**
     * Resets the failure state (e.g. correct password on an account that is then refused for another reason).
     * Conditional: a lock set by concurrent failures is never cleared.
     */
    public void resetAttempts(String userId) {
        Instant now = Instant.now();
        mongo.updateFirst(Query.query(new Criteria().andOperator(Criteria.where("_id").is(userId), notLocked(now))),
                new Update()
                        .set("failedLoginAttempts", 0)
                        .set("firstFailedLoginAt", null)
                        .inc("version", 1)
                        .currentDate("updatedAt"), User.class);
    }

    /** Resets the failure state after a successful login (without touching a concurrently set lock). */
    public void recordSuccess(String userId) {
        resetAttempts(userId);
        mongo.updateFirst(Query.query(Criteria.where("_id").is(userId)),
                new Update().set("lastLoginAt", Instant.now()).inc("version", 1).currentDate("updatedAt"),
                User.class);
    }
}
