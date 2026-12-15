package io.github.jaredmcc4.gtm.config;

import io.github.jaredmcc4.gtm.util.TiempoUtc;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JacksonException;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.module.SimpleModule;

import java.time.LocalDateTime;

/**
 * Serializa todos los LocalDateTime de la API como ISO-8601 UTC con sufijo Z
 * y acepta Z, offsets explícitos o valores naive interpretados como UTC.
 */
@Configuration
public class JacksonTimeConfig {

    @Bean
    public JsonMapperBuilderCustomizer utcLocalDateTimeCustomizer() {
        return builder -> {
            SimpleModule module = new SimpleModule("gtm-utc-temporal");
            module.addSerializer(LocalDateTime.class, new ValueSerializer<LocalDateTime>() {
                @Override
                public void serialize(LocalDateTime value, JsonGenerator gen, SerializationContext context)
                        throws JacksonException {
                    if (value == null) {
                        gen.writeNull();
                    } else {
                        gen.writeString(TiempoUtc.formatoIso(value));
                    }
                }
            });
            module.addDeserializer(LocalDateTime.class, new ValueDeserializer<LocalDateTime>() {
                @Override
                public LocalDateTime deserialize(JsonParser parser, DeserializationContext context)
                        throws JacksonException {
                    if (parser.hasToken(JsonToken.VALUE_NULL)) {
                        return null;
                    }
                    String texto = parser.getValueAsString();
                    if (texto == null) {
                        return null;
                    }
                    try {
                        return TiempoUtc.parsear(texto);
                    } catch (IllegalArgumentException e) {
                        throw InvalidFormatException.from(parser, e.getMessage(), texto, LocalDateTime.class);
                    }
                }
            });
            builder.addModule(module);
        };
    }
}
