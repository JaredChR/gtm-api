package io.github.jaredmcc4.gtm.config;

import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.exc.InvalidFormatException;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.time.LocalDateTime;

/**
 * Serializa todos los LocalDateTime de la API como ISO-8601 UTC con sufijo Z
 * y acepta Z, offsets explícitos o valores naive interpretados como UTC.
 */
@Configuration
public class JacksonTimeConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer utcLocalDateTimeCustomizer() {
        return builder -> {
            builder.serializerByType(LocalDateTime.class, new JsonSerializer<LocalDateTime>() {
                @Override
                public void serialize(LocalDateTime value, JsonGenerator gen, SerializerProvider serializers)
                        throws IOException {
                    if (value == null) {
                        gen.writeNull();
                    } else {
                        gen.writeString(TiempoUtc.formatoIso(value));
                    }
                }
            });
            builder.deserializerByType(LocalDateTime.class, new JsonDeserializer<LocalDateTime>() {
                @Override
                public LocalDateTime deserialize(JsonParser parser, DeserializationContext context)
                        throws IOException {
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
        };
    }
}
