package it.mypersonalchef.auth;

import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface RefreshTokenRepository extends MongoRepository<RefreshToken, String> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    List<RefreshToken> findByFamily(String family);

    List<RefreshToken> findByUserId(String userId);

    void deleteByFamily(String family);

    void deleteByUserId(String userId);
}
