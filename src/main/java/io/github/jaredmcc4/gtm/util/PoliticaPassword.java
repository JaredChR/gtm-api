package io.github.jaredmcc4.gtm.util;

import java.nio.charset.StandardCharsets;

/** BCrypt admite 72 bytes, no caracteres: las tildes y los emojis ocupan más de uno. */
public final class PoliticaPassword {

    private static final int MAX_BYTES = 72;

    private PoliticaPassword() {
    }

    public static void exigirLongitudAdmitida(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new IllegalArgumentException("La contraseña es demasiado larga: admite 72 bytes como máximo.");
        }
    }
}