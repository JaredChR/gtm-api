package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Etiqueta;
import io.github.jaredmcc4.gtm.domain.Subtarea;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.repository.EtiquetaRepository;
import io.github.jaredmcc4.gtm.repository.SubtareaRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("SEC-007 - creación ignora IDs impuestos por el cliente")
class ObjectAuthorizationRegressionTest {

    @Mock private EtiquetaRepository etiquetaRepository;
    @Mock private SubtareaRepository subtareaRepository;
    @Mock private TareaRepository tareaRepository;
    @Mock private LimitesUsoService limitesUsoService;

    @Test
    @DisplayName("crearEtiqueta no permite reutilizar el ID de una etiqueta ajena")
    void crearEtiquetaIgnoraIdDelCliente() {
        Usuario usuario = Usuario.builder().id(1L).email("propio@example.com").build();
        Etiqueta conIdAjeno = Etiqueta.builder()
                .id(99L)
                .nombre("Estudio")
                .colorHex("#24547A")
                .build();
        when(etiquetaRepository.existsByUsuarioIdAndNombre(1L, "Estudio")).thenReturn(false);
        when(etiquetaRepository.save(any(Etiqueta.class))).thenAnswer(inv -> inv.getArgument(0));

        Etiqueta creada = new EtiquetaServiceImpl(etiquetaRepository, limitesUsoService).crearEtiqueta(conIdAjeno, usuario);

        assertThat(creada.getId()).isNull();
        assertThat(creada.getUsuario()).isSameAs(usuario);
        ArgumentCaptor<Etiqueta> captor = ArgumentCaptor.forClass(Etiqueta.class);
        verify(etiquetaRepository).save(captor.capture());
        assertThat(captor.getValue().getId()).isNull();
    }

    @Test
    @DisplayName("crearSubtarea no permite reutilizar el ID de una subtarea ajena")
    void crearSubtareaIgnoraIdDelCliente() {
        Usuario usuario = Usuario.builder().id(1L).build();
        Tarea tarea = Tarea.builder().id(5L).usuario(usuario).titulo("Tarea propia").build();
        Subtarea conIdAjeno = Subtarea.builder()
                .id(77L)
                .titulo("Repasar apuntes")
                .completada(false)
                .build();
        when(tareaRepository.findByIdAndUsuarioId(5L, 1L)).thenReturn(Optional.of(tarea));
        when(subtareaRepository.save(any(Subtarea.class))).thenAnswer(inv -> inv.getArgument(0));

        Subtarea creada = new SubtareaServiceImpl(tareaRepository, subtareaRepository, mock(LimitesUsoService.class))
                .crearSubtarea(5L, conIdAjeno, 1L);

        assertThat(creada.getId()).isNull();
        assertThat(creada.getTarea()).isSameAs(tarea);
        ArgumentCaptor<Subtarea> captor = ArgumentCaptor.forClass(Subtarea.class);
        verify(subtareaRepository).save(captor.capture());
        assertThat(captor.getValue().getId()).isNull();
    }
}
