package it.mypersonalchef.config;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.proc.SecurityContext;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.InvalidKeySpecException;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/** RS256 key material, JwtEncoder and JwtDecoder. */
@Configuration
public class JwtConfig {

    private static final Logger log = LoggerFactory.getLogger(JwtConfig.class);

    @Bean
    RSAKey rsaKey(AppProperties props, Environment env) {
        String privatePem = props.security().jwt().privateKey();
        String publicPem = props.security().jwt().publicKey();
        boolean hasPrivate = privatePem != null && !privatePem.isBlank();
        boolean hasPublic = publicPem != null && !publicPem.isBlank();

        try {
            RSAPrivateKey privateKey;
            RSAPublicKey publicKey;
            if (hasPrivate && hasPublic) {
                KeyFactory factory = KeyFactory.getInstance("RSA");
                privateKey = (RSAPrivateKey) factory.generatePrivate(
                        new PKCS8EncodedKeySpec(decodePem(privatePem)));
                publicKey = (RSAPublicKey) factory.generatePublic(
                        new X509EncodedKeySpec(decodePem(publicPem)));
            } else if (!hasPrivate && !hasPublic && env.acceptsProfiles(Profiles.of("dev", "test"))) {
                log.warn("JWT_PRIVATE_KEY / JWT_PUBLIC_KEY not set: generating an in-memory RSA key pair. "
                        + "Tokens will be invalid after a restart. Do not use this outside dev/test.");
                KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
                generator.initialize(2048);
                KeyPair pair = generator.generateKeyPair();
                privateKey = (RSAPrivateKey) pair.getPrivate();
                publicKey = (RSAPublicKey) pair.getPublic();
            } else {
                throw new IllegalStateException(
                        "Both JWT_PRIVATE_KEY (PKCS#8 PEM) and JWT_PUBLIC_KEY (X.509 PEM) must be set");
            }
            RSAKey.Builder builder = new RSAKey.Builder(publicKey).privateKey(privateKey);
            RSAKey withoutId = builder.build();
            return builder.keyID(withoutId.computeThumbprint().toString()).build();
        } catch (NoSuchAlgorithmException | InvalidKeySpecException | com.nimbusds.jose.JOSEException e) {
            throw new IllegalStateException("Invalid JWT key configuration", e);
        }
    }

    @Bean
    JwtEncoder jwtEncoder(RSAKey rsaKey) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<SecurityContext>(new JWKSet(rsaKey)));
    }

    @Bean
    JwtDecoder jwtDecoder(RSAKey rsaKey, AppProperties props) {
        try {
            NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(rsaKey.toRSAPublicKey()).build();
            // Default validators already include the timestamp (exp/nbf) check plus the issuer check.
            decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(props.security().jwt().issuer()));
            return decoder;
        } catch (com.nimbusds.jose.JOSEException e) {
            throw new IllegalStateException("Invalid JWT public key", e);
        }
    }

    /** Accepts PEM with or without headers, and with literal "\n" sequences (common in env vars). */
    static byte[] decodePem(String pem) {
        String body = pem.replace("\\n", "\n")
                .replaceAll("-----(BEGIN|END)[A-Z ]+-----", "")
                .replaceAll("\\s", "");
        return Base64.getDecoder().decode(body);
    }
}
