package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.builders.TareaTestBuilder;
import io.github.jaredmcc4.gtm.builders.UsuarioTestBuilder;
import io.github.jaredmcc4.gtm.domain.Etiqueta;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.dto.tarea.ActualizarTareaRequest;
import io.github.jaredmcc4.gtm.dto.tarea.FiltrosTarea;
import io.github.jaredmcc4.gtm.exception.ResourceNotFoundException;
import io.github.jaredmcc4.gtm.repository.EtiquetaRepository;
import io.github.jaredmcc4.gtm.repository.RecordatorioRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("TareaServiceImpl - Cobertura adicional")
class TareaServiceImplAdditionalTest {

    @Mock
    private TareaRepository tareaRepository;

    @Mock
    private EtiquetaRepository etiquetaRepository;

    @Mock
    private RecordatorioRepository recordatorioRepository;

    @Mock
    private LimitesUsoService limitesUsoService;

    @Mock
    private io.github.jaredmcc4.gtm.repository.AdjuntoRepository adjuntoRepository;

    @Mock
    private ArchivosAdjuntos archivosAdjuntos;

    @InjectMocks
    private TareaServiceImpl tareaService;

    private Usuario usuario;
    private Tarea tarea;
    private Pageable pageable;

    @BeforeEach
    void setUp() {
        usuario = UsuarioTestBuilder.unUsuario().conId(1L).build();
        tarea = TareaTestBuilder.unaTarea()
                .conId(50L)
                .conUsuario(usuario)
                .build();
        pageable = PageRequest.of(0, 5);
    }

    @Test
    @DisplayName("obtenerTareasPorUsuarioId usa el mismo orden que el listado filtrado")
    void deberiaObtenerTareasPorUsuarioId() {
        Page<Tarea> page = new PageImpl<>(List.of(tarea), pageable, 1);
        FiltrosTarea sinFiltros = new FiltrosTarea(null, null, null, null, null, null);
        when(tareaRepository.buscarConFiltros(1L, sinFiltros, pageable)).thenReturn(page);

        Page<Tarea> resultado = tareaService.obtenerTareasPorUsuarioId(1L, pageable);

        assertThat(resultado.getContent()).hasSize(1);
    }

    @Test
    @DisplayName("buscarTareasConFiltros delega todos los filtros y normaliza texto")
    void deberiaDelegarFiltrosCombinados() {
        LocalDateTime desde = LocalDateTime.of(2026, 12, 1, 0, 0);
        LocalDateTime hasta = LocalDateTime.of(2026, 12, 31, 23, 59);
        FiltrosTarea esperados = new FiltrosTarea(
                Tarea.EstadoTarea.PENDIENTE, Tarea.Prioridad.ALTA, "examen", 3L, desde, hasta);
        when(tareaRepository.buscarConFiltros(1L, esperados, pageable)).thenReturn(Page.empty());

        tareaService.buscarTareasConFiltros(1L, new FiltrosTarea(
                Tarea.EstadoTarea.PENDIENTE, Tarea.Prioridad.ALTA, "  examen  ", 3L, desde, hasta), pageable);

        verify(tareaRepository).buscarConFiltros(1L, esperados, pageable);
    }

    @Test
    @DisplayName("buscarTareasConFiltros rechaza rango invertido o excesivo")
    void deberiaRechazarRangoInvalido() {
        LocalDateTime desde = LocalDateTime.of(2026, 12, 31, 0, 0);
        LocalDateTime hasta = LocalDateTime.of(2026, 12, 1, 0, 0);
        FiltrosTarea rangoInvertido = new FiltrosTarea(null, null, null, null, desde, hasta);
        LocalDateTime inicioLejano = LocalDateTime.of(2026, 1, 1, 0, 0);
        LocalDateTime finLejano = LocalDateTime.of(2027, 6, 1, 0, 0);

        assertThatThrownBy(() -> tareaService.buscarTareasConFiltros(1L, rangoInvertido, pageable))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> tareaService.obtenerTareasEnRango(1L, inicioLejano, finLejano))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> tareaService.obtenerTareasEnRango(1L, null, hasta))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("obtenerTareasProximasVencimiento valida el rango de días")
    void deberiaValidarDiasProximasVencer() {
        assertThatThrownBy(() -> tareaService.obtenerTareasProximasVencimiento(1L, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tareaService.obtenerTareasProximasVencimiento(1L, 91))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("obtenerTareasPorEtiquetaId debe consultar por etiqueta y usuario")
    void deberiaObtenerTareasPorEtiqueta() {
        Page<Tarea> page = new PageImpl<>(List.of(tarea), pageable, 1);
        when(tareaRepository.findByUsuarioIdAndEtiquetaId(1L, 7L, pageable)).thenReturn(page);

        Page<Tarea> resultado = tareaService.obtenerTareasPorEtiquetaId(7L, 1L, pageable);

        assertThat(resultado.getContent()).hasSize(1);
        verify(tareaRepository).findByUsuarioIdAndEtiquetaId(1L, 7L, pageable);
    }

    @Test
    @DisplayName("contarTareasPorEstado debe devolver el valor del repositorio")
    void deberiaContarTareasPorEstado() {
        when(tareaRepository.countByUsuarioIdAndEstado(1L, Tarea.EstadoTarea.PENDIENTE)).thenReturn(5L);

        long resultado = tareaService.contarTareasPorEstado(1L, Tarea.EstadoTarea.PENDIENTE);

        assertThat(resultado).isEqualTo(5L);
    }

    @Test
    @DisplayName("validarTarea debe rechazar títulos solo con espacios")
    void deberiaRechazarTituloSoloEspacios() {
        Tarea invalida = TareaTestBuilder.unaTarea()
                .conTitulo("   ")
                .build();

        assertThatThrownBy(() -> tareaService.crearTarea(invalida, usuario))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("actualizarTarea debe mantener los valores si no hay cambios")
    void deberiaMantenerValoresSiNoHayCambios() {
        when(tareaRepository.findByIdAndUsuarioId(50L, 1L)).thenReturn(Optional.of(tarea));
        when(tareaRepository.saveAndFlush(any(Tarea.class))).thenReturn(tarea);

        Tarea resultado = tareaService.actualizarTarea(50L, new ActualizarTareaRequest(), 1L);

        assertThat(resultado.getTitulo()).isEqualTo(tarea.getTitulo());
        assertThat(resultado.getEstado()).isEqualTo(tarea.getEstado());
        assertThat(resultado.getPrioridad()).isEqualTo(tarea.getPrioridad());
    }

    @Test
    @DisplayName("actualizarTarea debe aplicar nueva descripción y fecha de vencimiento")
    void deberiaActualizarDescripcionYFecha() {
        LocalDateTime nuevaFecha = LocalDateTime.now().plusDays(3);
        ActualizarTareaRequest actualizacion = new ActualizarTareaRequest();
        actualizacion.setDescripcion("Nueva descripción");
        actualizacion.setFechaVencimiento(nuevaFecha);

        when(tareaRepository.findByIdAndUsuarioId(50L, 1L)).thenReturn(Optional.of(tarea));
        when(tareaRepository.saveAndFlush(any(Tarea.class))).thenAnswer(inv -> inv.getArgument(0));

        Tarea resultado = tareaService.actualizarTarea(50L, actualizacion, 1L);

        assertThat(resultado.getDescripcion()).isEqualTo("Nueva descripción");
        assertThat(resultado.getFechaVencimiento()).isEqualTo(nuevaFecha);
    }

    @Test
    @DisplayName("actualizarTarea debe limpiar descripción y fecha con null explícito")
    void deberiaLimpiarDescripcionYFechaConNullExplicito() {
        tarea.setDescripcion("Descripción previa");
        tarea.setFechaVencimiento(LocalDateTime.now().plusDays(3));
        tarea.setPrioridad(Tarea.Prioridad.ALTA);
        ActualizarTareaRequest actualizacion = new ActualizarTareaRequest();
        actualizacion.setDescripcion(null);
        actualizacion.setFechaVencimiento(null);

        when(tareaRepository.findByIdAndUsuarioId(50L, 1L)).thenReturn(Optional.of(tarea));
        when(tareaRepository.saveAndFlush(any(Tarea.class))).thenAnswer(inv -> inv.getArgument(0));

        Tarea resultado = tareaService.actualizarTarea(50L, actualizacion, 1L);

        assertThat(resultado.getDescripcion()).isNull();
        assertThat(resultado.getFechaVencimiento()).isNull();
        assertThat(resultado.getPrioridad()).isEqualTo(Tarea.Prioridad.ALTA);
    }

    @Test
    @DisplayName("crearTarea debe asociar solo etiquetas del usuario")
    void deberiaAsociarEtiquetasDelUsuarioAlCrear() {
        Etiqueta etiqueta = Etiqueta.builder().id(7L).usuario(usuario).nombre("Estudio").colorHex("#24547A").build();
        Tarea nueva = TareaTestBuilder.unaTarea().conTitulo("Estudiar cálculo").build();
        when(etiquetaRepository.findAllById(Set.of(7L))).thenReturn(List.of(etiqueta));
        when(tareaRepository.save(any(Tarea.class))).thenAnswer(inv -> inv.getArgument(0));

        Tarea resultado = tareaService.crearTarea(nueva, usuario, Set.of(7L));

        assertThat(resultado.getEtiquetas()).containsExactly(etiqueta);
        verify(tareaRepository).save(nueva);
    }

    @Test
    @DisplayName("crearTarea debe rechazar etiquetas de otro usuario sin guardar")
    void deberiaRechazarEtiquetasDeOtroUsuarioAlCrear() {
        Usuario otro = UsuarioTestBuilder.unUsuario().conId(99L).build();
        Etiqueta ajena = Etiqueta.builder().id(8L).usuario(otro).nombre("Ajena").colorHex("#AD263A").build();
        Tarea nueva = TareaTestBuilder.unaTarea().conTitulo("Tarea con etiqueta ajena").build();
        when(etiquetaRepository.findAllById(Set.of(8L))).thenReturn(List.of(ajena));

        assertThatThrownBy(() -> tareaService.crearTarea(nueva, usuario, Set.of(8L)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(tareaRepository, never()).save(any(Tarea.class));
    }

    @Test
    @DisplayName("actualizarTarea debe conservar etiquetas si el campo está ausente")
    void deberiaConservarEtiquetasSiCampoAusente() {
        Etiqueta etiqueta = Etiqueta.builder().id(7L).usuario(usuario).nombre("Estudio").colorHex("#24547A").build();
        tarea.setEtiquetas(Set.of(etiqueta));
        when(tareaRepository.findByIdAndUsuarioId(50L, 1L)).thenReturn(Optional.of(tarea));
        when(tareaRepository.saveAndFlush(any(Tarea.class))).thenAnswer(inv -> inv.getArgument(0));

        Tarea resultado = tareaService.actualizarTarea(50L, new ActualizarTareaRequest(), 1L);

        assertThat(resultado.getEtiquetas()).containsExactly(etiqueta);
        verify(etiquetaRepository, never()).findAllById(anyIterable());
    }

    @Test
    @DisplayName("actualizarTarea debe limpiar etiquetas con conjunto vacío")
    void deberiaLimpiarEtiquetasConConjuntoVacio() {
        Etiqueta etiqueta = Etiqueta.builder().id(7L).usuario(usuario).nombre("Estudio").colorHex("#24547A").build();
        tarea.setEtiquetas(Set.of(etiqueta));
        ActualizarTareaRequest actualizacion = new ActualizarTareaRequest();
        actualizacion.setEtiquetasIds(Set.of());
        when(tareaRepository.findByIdAndUsuarioId(50L, 1L)).thenReturn(Optional.of(tarea));
        when(tareaRepository.saveAndFlush(any(Tarea.class))).thenAnswer(inv -> inv.getArgument(0));

        Tarea resultado = tareaService.actualizarTarea(50L, actualizacion, 1L);

        assertThat(resultado.getEtiquetas()).isEmpty();
    }
}
