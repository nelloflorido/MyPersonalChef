package it.mypersonalchef.user;

import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface UserRepository extends MongoRepository<User, String> {

    /** The email must already be normalized (trim + lower case). */
    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);
}
