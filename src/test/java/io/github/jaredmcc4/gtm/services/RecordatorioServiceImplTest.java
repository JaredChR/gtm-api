package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Recordatorio;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.exception.ResourceNotFoundException;
import io.github.jaredmcc4.gtm.repository.RecordatorioRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.domain.Limit;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RecordatorioServiceImpl - recordatorios internos")
class RecordatorioServiceImplTest {

    @Mock private RecordatorioRepository recordatorioRepository;
    @Mock private TareaRepository tareaRepository;
    @Mock
    private LimitesUsoService limitesUsoService;

    @InjectMocks private RecordatorioServiceImpl service;

    private Tarea tarea(Long id, Tarea.EstadoTarea estado) {
        Usuario usuario = Usuario.builder().id(1L).email("u@example.com").build();
        return Tarea.builder().id(id).usuario(usuario).titulo("Tarea de prueba").estado(estado).build();
    }

    @Test
    @DisplayName("lista recordatorios propios y de una tarea autorizada")
    void deberiaListar() {
        Recordatorio recordatorio = Recordatorio.builder()
                .id(3L).tarea(tarea(5L, Tarea.EstadoTarea.PENDIENTE)).build();
        when(recordatorioRepository.findByTareaUsuarioIdAndEstadoInOrderByProgramadoParaAsc(eq(1L), any(), any()))
                .thenReturn(List.of(recordatorio));
        when(tareaRepository.findByIdAndUsuarioId(5L, 1L))
                .thenReturn(Optional.of(tarea(5L, Tarea.EstadoTarea.PENDIENTE)));
        when(recordatorioRepository.findByTareaIdOrderByProgramadoParaAsc(5L))
                .thenReturn(List.of(recordatorio));

        assertThat(service.listarPorUsuario(1L)).hasSize(1);
        assertThat(service.listarPorTarea(5L, 1L)).hasSize(1);
    }

    @Test
    @DisplayName("rechaza listar recordatorios de una tarea ajena")
    void deberiaRechazarTareaAjena() {
        when(tareaRepository.findByIdAndUsuarioId(5L, 2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.listarPorTarea(5L, 2L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("crea un recordatorio futuro para una tarea abierta")
    void deberiaCrear() {
        LocalDateTime futuro = LocalDateTime.now(ZoneOffset.UTC).plusHours(1);
        when(tareaRepository.findByIdAndUsuarioId(5L, 1L))
                .thenReturn(Optional.of(tarea(5L, Tarea.EstadoTarea.PENDIENTE)));
        when(recordatorioRepository.save(any(Recordatorio.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Recordatorio creado = service.crear(5L, 1L, futuro);

        assertThat(creado.getEstado()).isEqualTo(Recordatorio.EstadoRecordatorio.PENDIENTE);
        assertThat(creado.getProgramadoPara()).isEqualTo(futuro);
        assertThat(creado.getTarea().getId()).isEqualTo(5L);
    }

    @Test
    @DisplayName("rechaza crear recordatorios en tareas cerradas o fechas pasadas")
    void deberiaValidarCreacion() {
        LocalDateTime futuro = LocalDateTime.now(ZoneOffset.UTC).plusHours(1);
        LocalDateTime pasado = LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1);

        when(tareaRepository.findByIdAndUsuarioId(1L, 1L))
                .thenReturn(Optional.of(tarea(1L, Tarea.EstadoTarea.COMPLETADA)));
        assertThatThrownBy(() -> service.crear(1L, 1L, futuro))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cerradas");

        when(tareaRepository.findByIdAndUsuarioId(2L, 1L))
                .thenReturn(Optional.of(tarea(2L, Tarea.EstadoTarea.PENDIENTE)));
        assertThatThrownBy(() -> service.crear(2L, 1L, pasado))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("futura");
        assertThatThrownBy(() -> service.crear(2L, 1L, null))
                .isInstanceOf(IllegalArgumentException.class);

        verify(recordatorioRepository, never()).save(any());
    }

    @Test
    @DisplayName("marca leído solo un recordatorio notificado propio")
    void deberiaMarcarLeido() {
        Recordatorio notificado = Recordatorio.builder()
                .id(8L).tarea(tarea(5L, Tarea.EstadoTarea.PENDIENTE))
                .estado(Recordatorio.EstadoRecordatorio.NOTIFICADO).build();
        when(recordatorioRepository.findByIdAndTareaUsuarioId(8L, 1L))
                .thenReturn(Optional.of(notificado));
        when(recordatorioRepository.save(notificado)).thenReturn(notificado);

        Recordatorio leido = service.marcarLeido(8L, 1L);

        assertThat(leido.getEstado()).isEqualTo(Recordatorio.EstadoRecordatorio.LEIDO);
        assertThat(leido.getLeidoEn()).isNotNull();
    }

    @Test
    @DisplayName("rechaza marcar leído un recordatorio pendiente y uno ajeno")
    void deberiaRechazarLecturaInvalida() {
        Recordatorio pendiente = Recordatorio.builder()
                .id(9L).tarea(tarea(5L, Tarea.EstadoTarea.PENDIENTE))
                .estado(Recordatorio.EstadoRecordatorio.PENDIENTE).build();
        when(recordatorioRepository.findByIdAndTareaUsuarioId(9L, 1L))
                .thenReturn(Optional.of(pendiente));
        assertThatThrownBy(() -> service.marcarLeido(9L, 1L))
                .isInstanceOf(IllegalArgumentException.class);

        when(recordatorioRepository.findByIdAndTareaUsuarioId(10L, 2L))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.marcarLeido(10L, 2L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @DisplayName("procesa pendientes una sola vez y cancela los de tareas cerradas")
    void deberiaProcesarPendientes() {
        Recordatorio abierto = Recordatorio.builder()
                .id(1L).tarea(tarea(5L, Tarea.EstadoTarea.PENDIENTE))
                .estado(Recordatorio.EstadoRecordatorio.PENDIENTE).build();
        Recordatorio cerrado = Recordatorio.builder()
                .id(2L).tarea(tarea(6L, Tarea.EstadoTarea.COMPLETADA))
                .estado(Recordatorio.EstadoRecordatorio.PENDIENTE).build();
        when(recordatorioRepository.findByEstadoAndProgramadoParaLessThanEqualOrderByProgramadoParaAsc(
                eq(Recordatorio.EstadoRecordatorio.PENDIENTE), any(LocalDateTime.class), eq(Limit.of(200))))
                .thenReturn(List.of(abierto, cerrado));

        int notificados = service.procesarPendientes();

        assertThat(notificados).isEqualTo(1);
        assertThat(abierto.getEstado()).isEqualTo(Recordatorio.EstadoRecordatorio.NOTIFICADO);
        assertThat(abierto.getNotificadoEn()).isNotNull();
        assertThat(cerrado.getEstado()).isEqualTo(Recordatorio.EstadoRecordatorio.CANCELADO);
        assertThat(cerrado.getNotificadoEn()).isNull();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Recordatorio>> captor = ArgumentCaptor.forClass(List.class);
        verify(recordatorioRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).hasSize(2);
    }

    @Test
    @DisplayName("elimina un recordatorio propio y rechaza uno ajeno")
    void deberiaEliminar() {
        Recordatorio propio = Recordatorio.builder()
                .id(4L).tarea(tarea(5L, Tarea.EstadoTarea.PENDIENTE)).build();
        when(recordatorioRepository.findByIdAndTareaUsuarioId(4L, 1L))
                .thenReturn(Optional.of(propio));

        service.eliminar(4L, 1L);
        verify(recordatorioRepository).delete(propio);

        when(recordatorioRepository.findByIdAndTareaUsuarioId(4L, 2L))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.eliminar(4L, 2L))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
