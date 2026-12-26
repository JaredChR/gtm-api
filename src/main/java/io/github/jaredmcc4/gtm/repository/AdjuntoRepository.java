package io.github.jaredmcc4.gtm.repository;

import io.github.jaredmcc4.gtm.domain.Adjunto;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Repositorio para gestionar archivos adjuntos asociados a tareas.
 */
public interface AdjuntoRepository extends JpaRepository<Adjunto, Long> {

    /**
     * Lista los adjuntos de una tarea.
     *
     * @param tareaId identificador de la tarea
     * @return coleccion de adjuntos
     */
    public List<Adjunto> findByTareaId(Long tareaId);

    /** Solo las rutas: con las entidades cargadas, Hibernate impediría borrar su tarea. */
    @Query("SELECT a.path FROM Adjunto a WHERE a.tarea.id = :tareaId")
    List<String> findPathsByTareaId(@Param("tareaId") Long tareaId);

    @Query("SELECT a.path FROM Adjunto a WHERE a.tarea.usuario.id = :usuarioId")
    List<String> findPathsByUsuarioId(@Param("usuarioId") Long usuarioId);

    long countByTareaId(Long tareaId);

    @Query("SELECT COALESCE(SUM(a.sizeBytes), 0) FROM Adjunto a WHERE a.tarea.usuario.id = :usuarioId")
    long sumarBytesPorUsuarioId(@Param("usuarioId") Long usuarioId);

    /**
     * Busca un adjunto perteneciente a un usuario dado.
     *
     * @param adjuntoId id del adjunto
     * @param usuarioId id del propietario de la tarea
     * @return adjunto encontrado o vacio
     */
    public Optional<Adjunto> findByIdAndTareaUsuarioId(Long adjuntoId, Long usuarioId);

    /**
     * Elimina todos los adjuntos de una tarea.
     *
     * @param tareaId identificador de la tarea
     */
    public void deleteByTareaId(Long tareaId);
}
