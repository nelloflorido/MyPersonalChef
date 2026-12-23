package it.mypersonalchef.auth;

import it.mypersonalchef.config.AppProperties;
import it.mypersonalchef.user.User;
import java.time.Duration;
import java.time.Instant;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Issues short-lived RS256 access tokens (sub = userId, role, iat, exp). */
@Service
public class AccessTokenService {

    private final JwtEncoder encoder;
    private final String issuer;
    private final Duration ttl;

    public AccessTokenService(JwtEncoder encoder, AppProperties props) {
        this.encoder = encoder;
        this.issuer = props.security().jwt().issuer();
        this.ttl = props.security().jwt().accessTokenTtl();
    }

    public String issue(User user) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(user.getId())
                .claim("role", user.getRole().name())
                .issuedAt(now)
                .expiresAt(now.plus(ttl))
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    public long expiresInSeconds() {
        return ttl.toSeconds();
    }
}
