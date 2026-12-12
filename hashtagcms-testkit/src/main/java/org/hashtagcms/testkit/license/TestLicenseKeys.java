package org.hashtagcms.testkit.license;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTCreator;
import com.auth0.jwt.algorithms.Algorithm;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * Utility for generating in-memory RSA keypairs and signed JWT license tokens
 * for testing HashtagCMS applications.
 */
public final class TestLicenseKeys {

    private final RSAPublicKey publicKey;
    private final RSAPrivateKey privateKey;

    public TestLicenseKeys() {
        try {
            KeyPairGenerator kpg = KeyPairGenerator.getInstance("RSA");
            kpg.initialize(2048);
            KeyPair kp = kpg.generateKeyPair();
            this.publicKey = (RSAPublicKey) kp.getPublic();
            this.privateKey = (RSAPrivateKey) kp.getPrivate();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate test RSA keypair", e);
        }
    }

    public RSAPublicKey getPublicKey() {
        return publicKey;
    }

    public RSAPrivateKey getPrivateKey() {
        return privateKey;
    }

    /**
     * Returns the public key encoded in PEM format.
     */
    public String getPublicKeyPem() {
        String base64 = Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(publicKey.getEncoded());
        return "-----BEGIN PUBLIC KEY-----\n" + base64 + "\n-----END PUBLIC KEY-----\n";
    }

    /**
     * Signs a wildcard license key that entitles all packages ("*") and all domains ("*")
     * valid for 10 years.
     */
    public String signWildcardKey() {
        return signKey(List.of("*"), List.of("*"), Instant.now().plus(Duration.ofDays(3650)));
    }

    /**
     * Signs a license key for the specified packages and allowed domains.
     */
    public String signKey(List<String> packages, List<String> allowedDomains, Instant expiresAt) {
        JWTCreator.Builder b = JWT.create()
                .withIssuer("hashtagcms-testkit")
                .withIssuedAt(Instant.now())
                .withClaim("packages", packages)
                .withClaim("allowed_domains", allowedDomains);

        if (expiresAt != null) {
            b.withExpiresAt(expiresAt);
        }

        return b.sign(Algorithm.RSA256(publicKey, privateKey));
    }
}
