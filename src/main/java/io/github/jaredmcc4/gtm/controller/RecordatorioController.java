package io.github.jaredmcc4.gtm.controller;

import io.github.jaredmcc4.gtm.dto.recordatorio.CrearRecordatorioRequest;
import io.github.jaredmcc4.gtm.dto.recordatorio.RecordatorioDto;
import io.github.jaredmcc4.gtm.dto.response.ApiResponse;
import io.github.jaredmcc4.gtm.exception.UnauthorizedException;
import io.github.jaredmcc4.gtm.mapper.RecordatorioMapper;
import io.github.jaredmcc4.gtm.services.RecordatorioService;
import io.github.jaredmcc4.gtm.util.JwtExtractorUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * API v2 de recordatorios internos del usuario autenticado.
 */
@Slf4j
@RestController
@RequestMapping("/api/v2/recordatorios")
@RequiredArgsConstructor
@Tag(name = "Recordatorios", description = "Recordatorios internos de tareas")
public class RecordatorioController {

    private final RecordatorioService recordatorioService;
    private final RecordatorioMapper recordatorioMapper;

    private Long requireUsuarioId(Jwt jwt) {
        if (jwt == null) {
            throw new UnauthorizedException("Sesión requerida.");
        }
        return JwtExtractorUtil.extractUsuarioId(jwt);
    }

    @Operation(summary = "Listar recordatorios del usuario")
    @GetMapping
    public ResponseEntity<ApiResponse<List<RecordatorioDto>>> listar(@AuthenticationPrincipal Jwt jwt) {
        Long usuarioId = requireUsuarioId(jwt);
        List<RecordatorioDto> dtos = recordatorioService.listarPorUsuario(usuarioId)
                .stream()
                .map(recordatorioMapper::toDto)
                .toList();
        return ResponseEntity.ok(ApiResponse.success("Recordatorios obtenidos", dtos));
    }

    @Operation(summary = "Listar recordatorios de una tarea")
    @GetMapping("/tarea/{tareaId}")
    public ResponseEntity<ApiResponse<List<RecordatorioDto>>> listarPorTarea(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long tareaId) {
        Long usuarioId = requireUsuarioId(jwt);
        List<RecordatorioDto> dtos = recordatorioService.listarPorTarea(tareaId, usuarioId)
                .stream()
                .map(recordatorioMapper::toDto)
                .toList();
        return ResponseEntity.ok(ApiResponse.success("Recordatorios de la tarea", dtos));
    }

    @Operation(summary = "Crear recordatorio interno para una tarea")
    @PostMapping("/tarea/{tareaId}")
    public ResponseEntity<ApiResponse<RecordatorioDto>> crear(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long tareaId,
            @Valid @RequestBody CrearRecordatorioRequest request) {
        Long usuarioId = requireUsuarioId(jwt);
        var recordatorio = recordatorioService.crear(tareaId, usuarioId, request.getProgramadoPara());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Recordatorio creado", recordatorioMapper.toDto(recordatorio)));
    }

    @Operation(summary = "Marcar recordatorio notificado como leído")
    @PatchMapping("/{id}/leer")
    public ResponseEntity<ApiResponse<RecordatorioDto>> marcarLeido(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {
        Long usuarioId = requireUsuarioId(jwt);
        var recordatorio = recordatorioService.marcarLeido(id, usuarioId);
        return ResponseEntity.ok(ApiResponse.success("Recordatorio marcado como leído",
                recordatorioMapper.toDto(recordatorio)));
    }

    @Operation(summary = "Eliminar un recordatorio propio")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> eliminar(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {
        Long usuarioId = requireUsuarioId(jwt);
        recordatorioService.eliminar(id, usuarioId);
        return ResponseEntity.ok(ApiResponse.success("Recordatorio eliminado", null));
    }
}
