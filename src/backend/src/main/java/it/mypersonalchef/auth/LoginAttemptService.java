package it.mypersonalchef.auth;

import it.mypersonalchef.config.AppProperties;
import it.mypersonalchef.user.User;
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
 * Failed-login bookkeeping done with atomic single-document updates ($inc / $set), never read-modify-save,
 * so concurrent logins on the same account neither throw optimistic-locking errors nor lose attempts.
 */
@Service
public class LoginAttemptService {

    private static final Logger log = LoggerFactory.getLogger(LoginAttemptService.class);

    private final MongoTemplate mongo;
    private final AppProperties.Login config;

    public LoginAttemptService(MongoTemplate mongo, AppProperties props) {
        this.mongo = mongo;
        this.config = props.security().login();
    }

    /** Counts one failed attempt and locks the account when the threshold is reached within the window. */
    public void recordFailure(String userId) {
        Instant now = Instant.now();
        Query byId = Query.query(Criteria.where("_id").is(userId));

        // 1. Start a new window if there is none or it expired (only one concurrent caller matches).
        Query windowExpired = Query.query(new Criteria().andOperator(
                Criteria.where("_id").is(userId),
                new Criteria().orOperator(
                        Criteria.where("firstFailedLoginAt").is(null),
                        Criteria.where("firstFailedLoginAt").lt(now.minus(config.window())))));
        mongo.updateFirst(windowExpired,
                new Update().set("firstFailedLoginAt", now).set("failedLoginAttempts", 0), User.class);

        // 2. Atomic increment; the returned value is unique per concurrent caller.
        User updated = mongo.findAndModify(byId, new Update().inc("failedLoginAttempts", 1).inc("version", 1),
                FindAndModifyOptions.options().returnNew(true), User.class);
        if (updated == null || updated.getFailedLoginAttempts() < config.maxFailedAttempts()) {
            return;
        }

        // 3. Threshold reached: lock and restart the counter.
        mongo.updateFirst(byId, new Update()
                .set("lockedUntil", now.plus(config.lockDuration()))
                .set("failedLoginAttempts", 0)
                .set("firstFailedLoginAt", null)
                .inc("version", 1), User.class);
        log.warn("Account locked after repeated failed logins: userId={}", userId);
    }

    /** Resets the failure state after a successful login. */
    public void recordSuccess(String userId) {
        mongo.updateFirst(Query.query(Criteria.where("_id").is(userId)), new Update()
                .set("failedLoginAttempts", 0)
                .set("firstFailedLoginAt", null)
                .set("lockedUntil", null)
                .set("lastLoginAt", Instant.now())
                .inc("version", 1), User.class);
    }
}
