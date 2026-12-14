package io.github.jaredmcc4.gtm.mapper;

import io.github.jaredmcc4.gtm.domain.Recordatorio;
import io.github.jaredmcc4.gtm.dto.recordatorio.RecordatorioDto;
import org.springframework.stereotype.Component;

/**
 * Convierte recordatorios de dominio a DTO sin exponer la entidad JPA.
 */
@Component
public class RecordatorioMapper {

    public RecordatorioDto toDto(Recordatorio recordatorio) {
        if (recordatorio == null) {
            return null;
        }
        return RecordatorioDto.builder()
                .id(recordatorio.getId())
                .tareaId(recordatorio.getTarea() != null ? recordatorio.getTarea().getId() : null)
                .programadoPara(recordatorio.getProgramadoPara())
                .estado(recordatorio.getEstado())
                .notificadoEn(recordatorio.getNotificadoEn())
                .leidoEn(recordatorio.getLeidoEn())
                .createdAt(recordatorio.getCreatedAt())
                .build();
    }
}
