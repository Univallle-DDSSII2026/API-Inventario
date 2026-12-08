package co.edu.univalle.inventario.repository;

import java.util.Collection;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;

/**
 * Repositorio de la consulta de existencias (DAO, Data Access Layer; HU_CUTIT_02).
 */
public interface ExistenciasRepository extends Repository<Articulo, Long> {

    /**
     * Busca los artículos cuyo código es igual al criterio o cuyo nombre lo contiene, sin importar mayúsculas,
     * ordenados por nombre ascendente. Un artículo que cumple ambas condiciones aparece una sola vez.
     * @param criterio texto ya validado y sin espacios en los extremos
     * @param pageable página pedida
     * @return la página de artículos encontrados
     */
    @Query(value = "SELECT a FROM Articulo a WHERE LOWER(a.codigo) = LOWER(:criterio) "
            + "OR LOWER(a.nombre) LIKE LOWER(CONCAT('%', :criterio, '%')) "
            + "ORDER BY LOWER(a.nombre), a.id",
            countQuery = "SELECT COUNT(a) FROM Articulo a WHERE LOWER(a.codigo) = LOWER(:criterio) "
                    + "OR LOWER(a.nombre) LIKE LOWER(CONCAT('%', :criterio, '%'))")
    Page<Articulo> buscar(@Param("criterio") String criterio, Pageable pageable);

    /**
     * Consulta un tipo de artículo, con búsqueda opcional por código exacto o nombre parcial.
     * @param tipo tipo de artículo solicitado
     * @param criterio texto validado y recortado, o null para listar el tipo completo
     * @param pageable página pedida
     * @return artículos ordenados por nombre e identificador
     */
    @Query(value = "SELECT a FROM Articulo a WHERE a.tipo = :tipo "
            + "AND (COALESCE(:criterio, '') = '' OR LOWER(a.codigo) = LOWER(:criterio) "
            + "OR LOWER(a.nombre) LIKE LOWER(CONCAT('%', :criterio, '%'))) "
            + "ORDER BY LOWER(a.nombre), a.id",
            countQuery = "SELECT COUNT(a) FROM Articulo a WHERE a.tipo = :tipo "
                    + "AND (COALESCE(:criterio, '') = '' OR LOWER(a.codigo) = LOWER(:criterio) "
                    + "OR LOWER(a.nombre) LIKE LOWER(CONCAT('%', :criterio, '%')))")
    Page<Articulo> buscarPorTipo(@Param("tipo") TipoArticulo tipo, @Param("criterio") String criterio,
            Pageable pageable);

    /**
     * Consulta los artículos cuyas existencias son estrictamente menores que su umbral mínimo (HU_CUTIT_07),
     * filtrados por los tipos indicados y ordenados por faltante descendente y nombre ascendente.
     * @param tipos tipos de artículo a incluir (al menos uno)
     * @param pageable página pedida
     * @return la página de artículos en stock bajo
     */
    @Query(value = "SELECT a FROM Articulo a WHERE a.existencias < a.umbralMinimo "
            + "AND a.tipo IN :tipos "
            + "ORDER BY (a.umbralMinimo - a.existencias) DESC, LOWER(a.nombre) ASC, a.id ASC",
            countQuery = "SELECT COUNT(a) FROM Articulo a WHERE a.existencias < a.umbralMinimo "
                    + "AND a.tipo IN :tipos")
    Page<Articulo> buscarEnStockBajo(@Param("tipos") Collection<TipoArticulo> tipos, Pageable pageable);
}
