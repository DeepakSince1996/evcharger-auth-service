package evcharger.auth.security;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import evcharger.auth.config.AuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/** Holds the RSA key pair used to sign access tokens and publishes the public half as a JWKS. */
@Component
public class JwtKeys {
    private static final Logger log = LoggerFactory.getLogger(JwtKeys.class);

    private final RSAKey rsaKey;

    public JwtKeys(AuthProperties properties) {
        AuthProperties.Jwt jwt = properties.jwt();
        try {
            this.rsaKey = StringUtils.hasText(jwt.privateKey()) ? load(jwt) : generate(jwt);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to initialise JWT signing keys: " + e.getMessage(), e);
        }
    }

    public RSAKey signingKey() {
        return rsaKey;
    }

    public RSAPublicKey publicKey() {
        try {
            return rsaKey.toRSAPublicKey();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public JWKSet publicJwks() {
        return new JWKSet(rsaKey.toPublicJWK());
    }

    private RSAKey generate(AuthProperties.Jwt jwt) throws Exception {
        log.warn("No auth.jwt.private-key configured - generated an ephemeral signing key. "
                + "Issued tokens become invalid on restart; configure a persistent key outside development.");
        RSAKeyGenerator generator = new RSAKeyGenerator(2048);
        generator.algorithm(JWSAlgorithm.RS256).keyUse(KeyUse.SIGNATURE);
        if (StringUtils.hasText(jwt.keyId())) {
            generator.keyID(jwt.keyId());
        } else {
            generator.keyIDFromThumbprint(true);
        }
        return generator.generate();
    }

    private RSAKey load(AuthProperties.Jwt jwt) throws Exception {
        KeyFactory factory = KeyFactory.getInstance("RSA");
        RSAPrivateCrtKey privateKey = (RSAPrivateCrtKey) factory.generatePrivate(
                new PKCS8EncodedKeySpec(decodePem(read(jwt.privateKey()))));
        RSAPublicKey publicKey = StringUtils.hasText(jwt.publicKey())
                ? (RSAPublicKey) factory.generatePublic(new X509EncodedKeySpec(decodePem(read(jwt.publicKey()))))
                : (RSAPublicKey) factory.generatePublic(
                        new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
        RSAKey.Builder builder = new RSAKey.Builder(publicKey)
                .privateKey(privateKey)
                .algorithm(JWSAlgorithm.RS256)
                .keyUse(KeyUse.SIGNATURE);
        if (StringUtils.hasText(jwt.keyId())) {
            builder.keyID(jwt.keyId());
        } else {
            builder.keyIDFromThumbprint();
        }
        return builder.build();
    }

    private static String read(String value) throws IOException {
        if (value.contains("-----BEGIN")) {
            return value;
        }
        Resource resource = new DefaultResourceLoader().getResource(value.trim());
        return new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }

    private static byte[] decodePem(String pem) {
        String body = pem.replaceAll("-----(BEGIN|END)[A-Z ]+-----", "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(body);
    }
}
