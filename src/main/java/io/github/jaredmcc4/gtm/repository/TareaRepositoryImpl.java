package io.github.jaredmcc4.gtm.repository;

import io.github.jaredmcc4.gtm.domain.Etiqueta;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.dto.tarea.FiltrosTarea;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Nulls;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Implementación con Criteria API para filtros combinados y orden seguro.
 */
public class TareaRepositoryImpl implements TareaRepositoryCustom {

    private static final Set<String> CAMPOS_ORDEN = Set.of(
            "id", "titulo", "prioridad", "estado", "fechaVencimiento", "createdAt", "updatedAt");

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<Tarea> buscarConFiltros(Long usuarioId, FiltrosTarea filtros, Pageable pageable) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Tarea> query = cb.createQuery(Tarea.class);
        Root<Tarea> root = query.from(Tarea.class);
        query.select(root)
                .where(construirPredicados(cb, root, usuarioId, filtros).toArray(Predicate[]::new));
        if (pageable.getSort().isSorted()) {
            List<Order> orders = new ArrayList<>();
            Sort.Direction ultimaDireccion = Sort.Direction.ASC;
            for (Sort.Order order : pageable.getSort()) {
                if (!CAMPOS_ORDEN.contains(order.getProperty())) {
                    throw new IllegalArgumentException("Campo de ordenamiento no permitido.");
                }
                orders.add(ordenar(cb, root, order.getProperty(), order.getDirection()));
                ultimaDireccion = order.getDirection();
            }
            // Desempate estable: sin él, dos páginas podrían repetir u omitir tareas.
            if (pageable.getSort().getOrderFor("id") == null) {
                orders.add(ordenar(cb, root, "id", ultimaDireccion));
            }
            query.orderBy(orders);
        }

        TypedQuery<Tarea> typedQuery = entityManager.createQuery(query);
        if (pageable.isPaged()) {
            typedQuery.setFirstResult((int) pageable.getOffset());
            typedQuery.setMaxResults(pageable.getPageSize());
        }
        List<Tarea> content = typedQuery.getResultList();

        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<Tarea> countRoot = countQuery.from(Tarea.class);
        countQuery.select(cb.count(countRoot));
        countQuery.where(construirPredicados(cb, countRoot, usuarioId, filtros).toArray(Predicate[]::new));
        long total = entityManager.createQuery(countQuery).getSingleResult();
        return new PageImpl<>(content, pageable, total);
    }

    /** MySQL pone los nulos primero en orden ascendente: las tareas sin fecha taparían las urgentes. */
    private static Order ordenar(CriteriaBuilder cb, Root<Tarea> root, String campo, Sort.Direction direccion) {
        Nulls nulos = "fechaVencimiento".equals(campo) ? Nulls.LAST : Nulls.NONE;
        return direccion.isAscending() ? cb.asc(root.get(campo), nulos) : cb.desc(root.get(campo), nulos);
    }

    private List<Predicate> construirPredicados(CriteriaBuilder cb, Root<Tarea> root,
                                                 Long usuarioId, FiltrosTarea filtros) {
        List<Predicate> predicates = new ArrayList<>();
        predicates.add(cb.equal(root.get("usuario").get("id"), usuarioId));
        if (filtros.estado() != null) {
            predicates.add(cb.equal(root.get("estado"), filtros.estado()));
        }
        if (filtros.prioridad() != null) {
            predicates.add(cb.equal(root.get("prioridad"), filtros.prioridad()));
        }
        if (filtros.texto() != null) {
            String escaped = filtros.texto().toLowerCase(Locale.ROOT)
                    .replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_");
            String pattern = "%" + escaped + "%";
            predicates.add(cb.or(
                    cb.like(cb.lower(root.get("titulo")), pattern, '\\'),
                    cb.like(cb.lower(root.get("descripcion").as(String.class)), pattern, '\\')));
        }
        if (filtros.etiquetaId() != null) {
            // La clave (tarea, etiqueta) garantiza una sola fila por tarea: no hace falta DISTINCT.
            Join<Tarea, Etiqueta> etiquetaJoin = root.join("etiquetas", JoinType.INNER);
            predicates.add(cb.equal(etiquetaJoin.get("id"), filtros.etiquetaId()));
        }
        if (filtros.desde() != null) {
            predicates.add(cb.greaterThanOrEqualTo(root.get("fechaVencimiento"), filtros.desde()));
        }
        if (filtros.hasta() != null) {
            predicates.add(cb.lessThanOrEqualTo(root.get("fechaVencimiento"), filtros.hasta()));
        }
        return predicates;
    }
}
