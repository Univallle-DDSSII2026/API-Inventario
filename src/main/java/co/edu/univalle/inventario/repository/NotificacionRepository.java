package co.edu.univalle.inventario.repository;

import co.edu.univalle.inventario.model.Notificacion;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repositorio de notificaciones de stock bajo (DAO, Data Access Layer).
 */
public interface NotificacionRepository extends JpaRepository<Notificacion, Long> {

    /**
     * Busca las notificaciones "Pendiente" cuyo último intento (o su creación, si aún no hubo ninguno) ocurrió en
     * {@code limite} o antes, es decir, las que ya pueden reintentarse.
     * @param limite fecha y hora a partir de la cual el intervalo entre intentos ya se cumplió
     * @return identificadores de las notificaciones por reintentar, de la más antigua a la más reciente
     */
    @Query("""
            SELECT n.id FROM Notificacion n
            WHERE n.estado = 'Pendiente' AND COALESCE(n.fechaUltimoIntento, n.fechaCreacion) <= :limite
            ORDER BY n.id
            """)
    List<Long> findIdsPendientesDesde(@Param("limite") Instant limite);
}
