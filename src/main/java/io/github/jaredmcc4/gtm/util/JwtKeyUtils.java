package io.github.jaredmcc4.gtm.util;

import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

/**
 * Interpretación única del secreto HMAC compartida por la emisión (Nimbus),
 * la validación de recursos (Spring Security) y el resto de la aplicación.
 */
public final class JwtKeyUtils {

    public static final int MIN_KEY_BYTES = 32;
    private static final String ALGORITHM = "HmacSHA256";

    private JwtKeyUtils() {
    }

    /**
     * Acepta Base64, Base64URL y, como último recurso, texto UTF-8.
     */
    public static byte[] decodeSecret(String rawSecret) {
        if (rawSecret == null || rawSecret.isBlank()) {
            throw new IllegalArgumentException("La propiedad jwt.secret no puede ser vacía");
        }

        try {
            return Decoders.BASE64.decode(rawSecret);
        } catch (IllegalArgumentException | DecodingException ignored) {
            // Intenta la siguiente representación.
        }

        try {
            return Decoders.BASE64URL.decode(rawSecret);
        } catch (IllegalArgumentException | DecodingException ignored) {
            // Fallback final a texto plano.
        }

        return rawSecret.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Construye la clave HMAC y exige el mínimo de 256 bits para HS256.
     */
    public static SecretKey buildSecretKey(String rawSecret) {
        byte[] keyBytes = decodeSecret(rawSecret);
        if (keyBytes.length < MIN_KEY_BYTES) {
            throw new IllegalArgumentException("JWT secret debe tener al menos 256 bits (32 caracteres)");
        }
        return new SecretKeySpec(keyBytes, ALGORITHM);
    }
}
