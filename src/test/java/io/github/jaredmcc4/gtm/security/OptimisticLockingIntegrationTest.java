package io.github.jaredmcc4.gtm.security;

import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.exception.GlobalExceptionHandler;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(classes = io.github.jaredmcc4.gtm.GtmApiApplication.class)
@DisplayName("BE-004 - control optimista en edición concurrente de tareas")
class OptimisticLockingIntegrationTest {

    @Autowired private TareaRepository tareaRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        tareaRepository.deleteAll();
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
    }

    @AfterEach
    void tearDown() {
        tareaRepository.deleteAll();
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
    }

    @Test
    @DisplayName("dos ediciones concurrentes no se sobrescriben silenciosamente")
    void deberiaDetectarConflictoDeVersion() throws Exception {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        Long tareaId = tx.execute(status -> {
            Rol rol = rolRepository.save(Rol.builder().nombreRol("USER").build());
            Usuario usuario = usuarioRepository.save(Usuario.builder()
                    .email("concurrencia@example.com")
                    .contrasenaHash("hash")
                    .nombreUsuario("Concurrencia")
                    .activo(true)
                    .roles(Set.of(rol))
                    .build());
            return tareaRepository.save(Tarea.builder()
                    .usuario(usuario)
                    .titulo("Título inicial")
                    .build()).getId();
        });

        CountDownLatch lecturaA = new CountDownLatch(1);
        CountDownLatch escrituraB = new CountDownLatch(1);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<?> edicionA = executor.submit(() -> tx.execute(status -> {
                Tarea entidad = tareaRepository.findById(tareaId).orElseThrow();
                entidad.setTitulo("Edición A");
                lecturaA.countDown();
                try {
                    if (!escrituraB.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timeout esperando edición B");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
                tareaRepository.saveAndFlush(entidad);
                return null;
            }));

            assertThat(lecturaA.await(5, TimeUnit.SECONDS)).isTrue();
            tx.execute(status -> {
                Tarea entidad = tareaRepository.findById(tareaId).orElseThrow();
                entidad.setTitulo("Edición B");
                tareaRepository.saveAndFlush(entidad);
                return null;
            });
            escrituraB.countDown();

            assertThatThrownBy(() -> edicionA.get(5, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class)
                    .hasCauseInstanceOf(ObjectOptimisticLockingFailureException.class);
        } finally {
            escrituraB.countDown();
            executor.shutdownNow();
        }

        assertThat(tareaRepository.findById(tareaId).orElseThrow().getTitulo())
                .isEqualTo("Edición B");
    }

    @Test
    @DisplayName("el manejador global traduce el conflicto a 409")
    void deberiaTraducirConflictoA409() {
        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        var respuesta = handler.handleConcurrencyConflict(
                new ObjectOptimisticLockingFailureException(Tarea.class, 1L));

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(respuesta.getBody()).isNotNull();
        assertThat(respuesta.getBody().getSuccess()).isFalse();
        assertThat(respuesta.getBody().getMessage()).contains("modificado");
    }
}
