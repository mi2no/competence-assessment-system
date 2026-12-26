package org.wildfly.examples.auth;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.context.Initialized;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.json.bind.Jsonb;
import jakarta.json.bind.JsonbBuilder;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.wildfly.examples.user.User;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

/**
 * Issues RS256-signed JWTs. Verification is not done here: WildFly's MicroProfile JWT
 * subsystem checks every request against the public key (mp.jwt.verify.* in
 * microprofile-config.properties).
 *
 * <p>The key pair lives in {@code jwt.key-dir}. If it is missing, it is generated on
 * startup, so the prototype needs no manual setup. Deleting the files logs everyone out.</p>
 */
@ApplicationScoped
public class TokenService {

    /** Claim with the login method (= source_type.name) the user came from. */
    public static final String SOURCE_CLAIM = "src";

    static final String PRIVATE_KEY_FILE = "private.pem";
    static final String PUBLIC_KEY_FILE = "public.pem";

    @Inject
    @ConfigProperty(name = "jwt.key-dir")
    String keyDir;

    @Inject
    @ConfigProperty(name = "mp.jwt.verify.issuer")
    String issuer;

    @Inject
    @ConfigProperty(name = "jwt.lifetime", defaultValue = "PT8H")
    Duration lifetime;

    private PrivateKey privateKey;

    private final Jsonb jsonb = JsonbBuilder.create();
    private final Base64.Encoder base64Url = Base64.getUrlEncoder().withoutPadding();

    public record IssuedToken(String token, Instant expiresAt) {}

    /** Prepares the keys before the first request is served. */
    void onStartup(@Observes @Initialized(ApplicationScoped.class) Object ignored) {
        privateKey = loadOrCreateKeys(Path.of(keyDir));
    }

    public IssuedToken issue(User user, String sourceId) {
        final Instant now = Instant.now();
        final Instant expiresAt = now.plus(lifetime);
        final String userId = String.valueOf(user.getId());

        final Map<String, Object> header = Map.of("alg", "RS256", "typ", "JWT");

        final Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("iss", issuer);
        claims.put("sub", userId);
        claims.put("upn", userId);                                  // principal name in MP-JWT
        claims.put("groups", List.of(roleOf(user)));                // checked by @RolesAllowed
        claims.put(SOURCE_CLAIM, sourceId);
        claims.put("iat", now.getEpochSecond());
        claims.put("exp", expiresAt.getEpochSecond());
        claims.put("jti", UUID.randomUUID().toString());

        final String signingInput = encode(jsonb.toJson(header)) + "." + encode(jsonb.toJson(claims));

        try {
            final Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(privateKey);
            signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            return new IssuedToken(signingInput + "." + base64Url.encodeToString(signature.sign()), expiresAt);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot sign JWT", e);
        }
    }

    /** Roles are case-sensitive in @RolesAllowed, so they are always lower case. */
    public static String roleOf(User user) {
        return user.getType().toLowerCase(Locale.ROOT);
    }

    private String encode(String json) {
        return base64Url.encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    /* ---------------- keys ---------------- */

    private static PrivateKey loadOrCreateKeys(Path dir) {
        final Path privateFile = dir.resolve(PRIVATE_KEY_FILE);
        final Path publicFile = dir.resolve(PUBLIC_KEY_FILE);

        try {
            if (Files.exists(privateFile) && Files.exists(publicFile)) {
                final byte[] der = readPem(Files.readString(privateFile));
                return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
            }

            final KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            final KeyPair pair = generator.generateKeyPair();

            Files.createDirectories(dir);
            Files.writeString(privateFile, toPem("PRIVATE KEY", pair.getPrivate().getEncoded()));
            Files.writeString(publicFile, toPem("PUBLIC KEY", pair.getPublic().getEncoded()));
            System.out.println("Generated a new JWT key pair in " + dir.toAbsolutePath());

            return pair.getPrivate();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read or write JWT keys in " + dir, e);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Invalid JWT key in " + privateFile, e);
        }
    }

    private static String toPem(String type, byte[] der) {
        final String body = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(der);
        return "-----BEGIN " + type + "-----\n" + body + "\n-----END " + type + "-----\n";
    }

    private static byte[] readPem(String pem) {
        final String body = pem.replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(body);
    }
}
