package io.github.jaredmcc4.gtm.controller;

import io.github.jaredmcc4.gtm.dto.admin.AdminHealthDto;
import io.github.jaredmcc4.gtm.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.actuate.health.CompositeHealth;
import org.springframework.boot.actuate.health.HealthComponent;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.TreeMap;

/**
 * Expone salud sanitizada solo para administradores; nunca devuelve detalles
 * internos como URLs, credenciales o mensajes de error.
 */
@Slf4j
@RestController
@RequestMapping("/api/v2/admin")
@RequiredArgsConstructor
@Tag(name = "Administración", description = "Estado y observabilidad para administradores")
public class AdminHealthController {

    private final HealthEndpoint healthEndpoint;

    @Operation(summary = "Consultar estado sanitizado del backend (ADMIN)")
    @GetMapping("/health")
    public ResponseEntity<ApiResponse<AdminHealthDto>> health() {
        HealthComponent health = healthEndpoint.health();
        Map<String, String> components = new TreeMap<>();
        if (health instanceof CompositeHealth composite && composite.getComponents() != null) {
            composite.getComponents().forEach((nombre, componente) ->
                    components.put(nombre, componente.getStatus().getCode()));
        }
        AdminHealthDto dto = AdminHealthDto.builder()
                .status(health.getStatus().getCode())
                .checkedAt(LocalDateTime.now(ZoneOffset.UTC))
                .components(components)
                .build();
        log.info("Consulta de salud administrativa");
        return ResponseEntity.ok(ApiResponse.success("Estado del sistema", dto));
    }
}
