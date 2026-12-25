package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.util.JwtKeyUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Locale;

/**
 * Reconoce los navegadores donde el titular ya se identificó, para que agotar
 * desde fuera el cupo de login de una cuenta no le impida entrar (ADR-0013).
 * El valor es {@code vencimiento.firma}: no identifica a nadie ni da acceso.
 */
@Service
public class DispositivoConocidoService {

    public static final Duration VIGENCIA = Duration.ofDays(180);

    @Value("${jwt.secret}")
    private String secret;

    public String emitir(String email) {
        String vence = String.valueOf(Instant.now().plus(VIGENCIA).getEpochSecond());
        return vence + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(firmar(vence, email));
    }

    public boolean reconoce(String email, String valor) {
        if (valor == null) {
            return false;
        }
        String[] partes = valor.split("\\.", 2);
        if (partes.length != 2) {
            return false;
        }
        try {
            return MessageDigest.isEqual(firmar(partes[0], email), Base64.getUrlDecoder().decode(partes[1]))
                    && Long.parseLong(partes[0]) > Instant.now().getEpochSecond();
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** El prefijo separa este uso de la clave de la firma de los JWT. */
    private byte[] firmar(String vence, String email) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(JwtKeyUtils.buildSecretKey(secret));
            return mac.doFinal(("gtm-dispositivo|" + vence + "|" + email.trim().toLowerCase(Locale.ROOT))
                    .getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC-SHA256 no disponible", e);
        }
    }
}
