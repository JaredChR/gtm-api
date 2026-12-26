package io.github.jaredmcc4.gtm.util;

import org.springframework.util.StringUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

/**
 * Política temporal única de GTM: cada instante persistido y transportado se
 * representa en UTC. Los valores naive se interpretan como UTC por
 * compatibilidad; los offsets explícitos se convierten al mismo instante UTC.
 */
public final class TiempoUtc {

    private static final DateTimeFormatter FORMATO_UTC = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final Pattern TIENE_OFFSET = Pattern.compile("[+-]\\d{2}:?\\d{2}$");

    private TiempoUtc() {
    }

    public static LocalDateTime ahora() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }

    public static String formatoIso(LocalDateTime valorUtc) {
        if (valorUtc == null) {
            return null;
        }
        return valorUtc.format(FORMATO_UTC) + "Z";
    }

    public static LocalDateTime parsear(String valor) {
        if (!StringUtils.hasText(valor)) {
            throw new IllegalArgumentException("La fecha y hora es obligatoria.");
        }
        LocalDateTime fecha = interpretar(valor.trim());
        // Rango de DATETIME en MySQL; fuera de él fallarían la aritmética o la consulta.
        if (fecha.getYear() < 1000 || fecha.getYear() > 9999) {
            throw new IllegalArgumentException("El año debe estar entre 1000 y 9999.");
        }
        return fecha;
    }

    private static LocalDateTime interpretar(String limpio) {
        try {
            if (limpio.endsWith("Z") || limpio.endsWith("z") || TIENE_OFFSET.matcher(limpio).find()) {
                return OffsetDateTime.parse(limpio, DateTimeFormatter.ISO_OFFSET_DATE_TIME)
                        .withOffsetSameInstant(ZoneOffset.UTC)
                        .toLocalDateTime();
            }
            return LocalDateTime.parse(limpio, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(
                    "Fecha/hora inválida; usa ISO-8601 con zona UTC (Z) u offset explícito.");
        }
    }

    public static Instant aInstant(LocalDateTime valorUtc) {
        return valorUtc == null ? null : valorUtc.toInstant(ZoneOffset.UTC);
    }

    public static LocalDateTime desdeInstant(Instant instante) {
        return instante == null ? null : LocalDateTime.ofInstant(instante, ZoneOffset.UTC);
    }
}
