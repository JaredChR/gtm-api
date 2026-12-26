package io.github.jaredmcc4.gtm.security;

import io.github.jaredmcc4.gtm.domain.Etiqueta;
import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Subtarea;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.exception.CodigoError;
import io.github.jaredmcc4.gtm.exception.ReglaNegocioException;
import io.github.jaredmcc4.gtm.repository.AdjuntoRepository;
import io.github.jaredmcc4.gtm.repository.EtiquetaRepository;
import io.github.jaredmcc4.gtm.repository.RecordatorioRepository;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.SubtareaRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.services.AdjuntoService;
import io.github.jaredmcc4.gtm.services.EtiquetaService;
import io.github.jaredmcc4.gtm.services.RecordatorioService;
import io.github.jaredmcc4.gtm.services.SubtareaService;
import io.github.jaredmcc4.gtm.services.TareaService;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = io.github.jaredmcc4.gtm.GtmApiApplication.class,
        properties = {
                "app.limits.tasks-per-day=3",
                "app.limits.labels-per-user=2",
                "app.limits.attachments-per-task=2",
                "app.limits.subtasks-per-task=2",
                "app.limits.reminders-per-task=2",
                "app.rate-limit.enabled=true",
                "app.rate-limit.write-requests=2"
        }
)
@AutoConfigureMockMvc
@DisplayName("Topes de cantidad y límite de escrituras por cuenta")
class LimitesUsoIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private TareaService tareaService;
    @Autowired private EtiquetaService etiquetaService;
    @Autowired private AdjuntoService adjuntoService;
    @Autowired private AdjuntoRepository adjuntoRepository;
    @Autowired private TareaRepository tareaRepository;
    @Autowired private EtiquetaRepository etiquetaRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private RecordatorioService recordatorioService;
    @Autowired private RecordatorioRepository recordatorioRepository;
    @Autowired private SubtareaService subtareaService;
    @Autowired private SubtareaRepository subtareaRepository;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private io.github.jaredmcc4.gtm.services.CuentaService cuentaService;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    @Autowired private PlatformTransactionManager transactionManager;

    private Usuario ana;
    private Usuario luis;

    @BeforeEach
    void setUp() {
        limpiar();
        new TransactionTemplate(transactionManager).executeWithoutResult(estado -> {
            Rol rol = rolRepository.save(Rol.builder().nombreRol("USER").build());
            ana = usuarioRepository.save(usuario("ana@example.com", rol));
            luis = usuarioRepository.save(usuario("luis@example.com", rol));
        });
    }

    @AfterEach
    void limpiar() {
        adjuntoRepository.findAll().forEach(adjunto ->
                adjuntoService.eliminarAdjunto(adjunto.getId(), ana.getId()));
        recordatorioRepository.deleteAll();
        subtareaRepository.deleteAll();
        tareaRepository.deleteAll();
        etiquetaRepository.deleteAll();
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
    }

    private static Usuario usuario(String email, Rol rol) {
        return Usuario.builder().email(email).contrasenaHash("hash").nombreUsuario("Prueba")
                .activo(true).roles(Set.of(rol)).build();
    }

    private Tarea crearTarea(Usuario usuario) {
        return tareaService.crearTarea(Tarea.builder().titulo("Entrega").build(), usuario, null);
    }

    private static void rechazaCon(String codigo, org.assertj.core.api.ThrowableAssert.ThrowingCallable accion) {
        assertThatThrownBy(accion).isInstanceOfSatisfying(ReglaNegocioException.class,
                error -> assertThat(error.getCodigo()).isEqualTo(codigo));
    }

    @Test
    @DisplayName("limita las tareas creadas hoy, no las anteriores ni las de otra cuenta")
    void deberiaLimitarTareasPorDia() {
        Tarea antigua = crearTarea(ana);
        jdbc.update("update tareas set created_at = ? where id = ?", TiempoUtc.ahora().minusDays(2), antigua.getId());
        for (int i = 0; i < 3; i++) crearTarea(ana);

        rechazaCon(CodigoError.TASK_DAILY_LIMIT_REACHED, () -> crearTarea(ana));
        assertThatCode(() -> crearTarea(luis)).doesNotThrowAnyException();
        assertThat(tareaRepository.countByUsuarioId(ana.getId())).isEqualTo(4);
    }

    @Test
    @DisplayName("cambiar de zona horaria no reinicia el tope diario indefinidamente")
    void deberiaResistirCambiosDeZona() {
        int creadas = 0;
        for (int dia = 0; dia < 4; dia++) {
            // El efecto de cada cambio de zona: las tareas ya creadas quedan en «ayer».
            jdbc.update("update tareas set created_at = ?", TiempoUtc.ahora().minusHours(23));
            jdbc.update("update usuarios set zona_horaria = ?", zonaDondeAcabaDeEmpezarElDia());
            for (int i = 0; i < 3; i++) {
                try {
                    crearTarea(ana);
                    creadas++;
                } catch (ReglaNegocioException e) {
                    assertThat(e.getCodigo()).isEqualTo(CodigoError.TASK_DAILY_LIMIT_REACHED);
                }
            }
        }
        assertThat(creadas).isEqualTo(6);
    }

    private static String zonaDondeAcabaDeEmpezarElDia() {
        int hora = TiempoUtc.ahora().getHour();
        return java.time.ZoneOffset.ofHours(hora <= 12 ? -hora : 24 - hora).getId();
    }

    @Test
    @DisplayName("borrar la tarea o la cuenta durante una subida no deja el archivo huérfano")
    void deberiaEsperarALaSubidaAntesDeBorrar() throws Exception {
        MockMultipartFile archivo = new MockMultipartFile("file", "notas.pdf", "application/pdf",
                "%PDF-1.7\ncontenido".getBytes());
        Long tareaId = crearTarea(ana).getId();
        try (var pool = java.util.concurrent.Executors.newSingleThreadExecutor()) {
            var borrado = new java.util.concurrent.atomic.AtomicReference<java.util.concurrent.Future<?>>();
            Path ruta = new TransactionTemplate(transactionManager).execute(estado -> {
                Path guardado = Path.of(adjuntoService.subirAdjunto(tareaId, archivo, ana.getId()).getPath());
                borrado.set(pool.submit(() -> tareaService.eliminarTarea(tareaId, ana.getId())));
                assertThatThrownBy(() -> borrado.get().get(500, java.util.concurrent.TimeUnit.MILLISECONDS))
                        .isInstanceOf(java.util.concurrent.TimeoutException.class);
                return guardado;
            });
            borrado.get().get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(ruta).doesNotExist();
        }
        assertThat(adjuntoRepository.count()).isZero();
    }

    @Test
    @DisplayName("eliminar una cuenta borra todo con pocas sentencias, sin depender de su tamaño")
    void deberiaEliminarLaCuentaPorLotes() {
        for (int i = 0; i < 3; i++) {
            Long id = crearTarea(ana).getId();
            subtareaService.crearSubtarea(id, Subtarea.builder().titulo("Paso").build(), ana.getId());
            recordatorioService.crear(id, ana.getId(), TiempoUtc.ahora().plusDays(1));
        }
        crearTarea(luis);
        jdbc.update("update usuarios set password_hash = ?", passwordEncoder.encode("Password1!"));
        var estadisticas = entityManagerFactory.unwrap(org.hibernate.SessionFactory.class).getStatistics();
        estadisticas.setStatisticsEnabled(true);
        estadisticas.clear();

        cuentaService.eliminarCuenta(ana.getId(), "Password1!");

        assertThat(estadisticas.getPrepareStatementCount()).isLessThanOrEqualTo(15);
        assertThat(tareaRepository.count()).isEqualTo(1);
        assertThat(subtareaRepository.count()).isZero();
        assertThat(recordatorioRepository.count()).isZero();
        assertThat(usuarioRepository.findById(ana.getId())).isEmpty();
    }

    @Test
    @DisplayName("creaciones simultáneas no superan el tope")
    void deberiaRespetarElTopeEnConcurrencia() throws Exception {
        aLaVez(() -> crearTarea(ana));
        assertThat(tareaRepository.countByUsuarioId(ana.getId())).isEqualTo(3);
    }

    @RepeatedTest(5)
    @DisplayName("recordatorios y subtareas simultáneos no superan el tope de la tarea")
    void deberiaRespetarLosTopesDeCadaTarea() throws Exception {
        Long tareaId = crearTarea(ana).getId();
        aLaVez(() -> recordatorioService.crear(tareaId, ana.getId(), TiempoUtc.ahora().plusDays(1)));
        aLaVez(() -> subtareaService.crearSubtarea(tareaId, Subtarea.builder().titulo("Paso").build(), ana.getId()));

        assertThat(recordatorioRepository.countByTareaId(tareaId)).isEqualTo(2);
        assertThat(subtareaRepository.countByTareaId(tareaId)).isEqualTo(2);
    }

    @Test
    @DisplayName("si la transacción se revierte, el archivo subido no queda en el disco")
    void deberiaBorrarElArchivoAlRevertir() {
        Long tareaId = crearTarea(ana).getId();
        MockMultipartFile archivo = new MockMultipartFile("file", "notas.pdf", "application/pdf",
                "%PDF-1.7\ncontenido".getBytes());

        Path ruta = new TransactionTemplate(transactionManager).execute(estado -> {
            Path guardado = Path.of(adjuntoService.subirAdjunto(tareaId, archivo, ana.getId()).getPath());
            assertThat(guardado).exists();
            estado.setRollbackOnly();
            return guardado;
        });

        assertThat(adjuntoRepository.countByTareaId(tareaId)).isZero();
        assertThat(ruta).doesNotExist();
    }

    @Test
    @DisplayName("procesar recordatorios vencidos no consulta cada tarea por separado")
    void deberiaProcesarRecordatoriosSinConsultasPorTarea() {
        for (int i = 0; i < 3; i++) {
            recordatorioService.crear(crearTarea(ana).getId(), ana.getId(), TiempoUtc.ahora().plusDays(1));
        }
        jdbc.update("update recordatorios set programado_para = ?", TiempoUtc.ahora().minusMinutes(1));
        var estadisticas = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        estadisticas.setStatisticsEnabled(true);
        estadisticas.clear();

        assertThat(recordatorioService.procesarPendientes()).isEqualTo(3);
        assertThat(estadisticas.getEntityFetchCount()).isZero();
    }

    private static void aLaVez(Runnable creacion) throws Exception {
        try (ExecutorService hilos = Executors.newFixedThreadPool(6)) {
            List<Callable<Void>> intentos = IntStream.range(0, 6).<Callable<Void>>mapToObj(i -> () -> {
                try {
                    creacion.run();
                } catch (ReglaNegocioException esperado) {
                    // Solo deben entrar tantas como permita el tope.
                }
                return null;
            }).toList();
            for (var resultado : hilos.invokeAll(intentos)) resultado.get();
        }
    }

    @Test
    @DisplayName("limita etiquetas por cuenta y libera cupo al eliminar")
    void deberiaLimitarEtiquetas() {
        Etiqueta primera = crearEtiqueta("Cálculo");
        crearEtiqueta("Física");
        rechazaCon(CodigoError.LABEL_LIMIT_REACHED, () -> crearEtiqueta("Química"));

        etiquetaService.eliminarEtiqueta(primera.getId(), ana.getId());
        assertThatCode(() -> crearEtiqueta("Química")).doesNotThrowAnyException();
    }

    private Etiqueta crearEtiqueta(String nombre) {
        return etiquetaService.crearEtiqueta(Etiqueta.builder().nombre(nombre).colorHex("#3C7FC4").build(), ana);
    }

    @Test
    @DisplayName("limita los archivos de cada tarea por separado")
    void deberiaLimitarAdjuntosPorTarea() {
        Long primera = crearTarea(ana).getId();
        Long segunda = crearTarea(ana).getId();
        MockMultipartFile archivo = new MockMultipartFile("file", "notas.pdf", "application/pdf",
                "%PDF-1.7\ncontenido".getBytes());
        adjuntoService.subirAdjunto(primera, archivo, ana.getId());
        adjuntoService.subirAdjunto(primera, archivo, ana.getId());

        rechazaCon(CodigoError.ATTACHMENT_LIMIT_REACHED,
                () -> adjuntoService.subirAdjunto(primera, archivo, ana.getId()));
        assertThatCode(() -> adjuntoService.subirAdjunto(segunda, archivo, ana.getId())).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("limita las escrituras de cada cuenta sin afectar a lecturas ni a otras cuentas")
    void deberiaLimitarEscriturasPorCuenta() throws Exception {
        for (int i = 0; i < 2; i++) {
            assertThat(estadoAlBorrar("ana@example.com")).isNotEqualTo(429);
        }
        mockMvc.perform(delete("/api/v2/tareas/999").with(como("ana@example.com"))
                        .with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.codigo").value("RATE_LIMITED"));
        assertThat(estadoAlBorrar("luis@example.com")).isNotEqualTo(429);
        assertThat(mockMvc.perform(get("/api/v2/tareas").with(como("ana@example.com")))
                .andReturn().getResponse().getStatus()).isNotEqualTo(429);
    }

    private int estadoAlBorrar(String cuenta) throws Exception {
        return mockMvc.perform(delete("/api/v2/tareas/999").with(como(cuenta))
                .with(SecurityMockMvcRequestPostProcessors.csrf())).andReturn().getResponse().getStatus();
    }

    private static SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor como(String cuenta) {
        return SecurityMockMvcRequestPostProcessors.jwt().jwt(jwt -> jwt.subject(cuenta))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_USER"));
    }
}
