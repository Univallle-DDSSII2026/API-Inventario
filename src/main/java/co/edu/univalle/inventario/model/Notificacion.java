package co.edu.univalle.inventario.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Notificación de stock bajo enviada a la API de Notificaciones (HU_CUTIT_17). Nace "Pendiente" en la misma
 * transacción de la salida y pasa a "Enviada" cuando Notificaciones confirma la recepción, o a "No enviada" cuando
 * se agotan los reintentos (Model de MVC; DAS v1.3, Figura 5).
 */
@Entity
@Table(name = "notificacion")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notificacion {

    /** Estado inicial y mientras se reintenta el envío. */
    public static final String PENDIENTE = "Pendiente";

    /** Notificaciones confirmó la recepción. */
    public static final String ENVIADA = "Enviada";

    /** Fallaron el envío y todos los reintentos. */
    public static final String NO_ENVIADA = "No enviada";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "articulo_id", nullable = false)
    private Articulo articulo;

    @Column(nullable = false, length = 12)
    private String estado;

    /** Contenido completo del aviso (criterio 2) en JSON. */
    @Column(nullable = false, columnDefinition = "text")
    private String contenido;

    /** Cuerpo JSON de POST /notificaciones; se guarda para reenviar exactamente lo mismo. */
    @Column(name = "cuerpo_envio", nullable = false, columnDefinition = "text")
    private String cuerpoEnvio;

    /** Intentos de envío ya realizados: el primero más los reintentos. */
    @Column(nullable = false)
    private int intentos;

    @Column(name = "fecha_creacion", nullable = false)
    private Instant fechaCreacion;

    @Column(name = "fecha_ultimo_intento")
    private Instant fechaUltimoIntento;

    @Column(name = "fecha_envio")
    private Instant fechaEnvio;

    /**
     * Crea una notificación nueva, "Pendiente" y sin intentos de envío.
     * @param articulo artículo que quedó en stock bajo
     * @param contenido contenido completo del aviso (JSON)
     * @param cuerpoEnvio cuerpo JSON que se enviará a POST /notificaciones
     * @param ahora fecha y hora de creación
     * @return la notificación lista para guardar
     */
    public static Notificacion pendiente(Articulo articulo, String contenido, String cuerpoEnvio, Instant ahora) {
        Notificacion notificacion = new Notificacion();
        notificacion.articulo = articulo;
        notificacion.estado = PENDIENTE;
        notificacion.contenido = contenido;
        notificacion.cuerpoEnvio = cuerpoEnvio;
        notificacion.intentos = 0;
        notificacion.fechaCreacion = ahora;
        return notificacion;
    }

    /**
     * Indica si la notificación sigue esperando su envío o un reintento.
     * @return true si el estado es "Pendiente"
     */
    public boolean estaPendiente() {
        return PENDIENTE.equals(estado);
    }

    /**
     * Registra el resultado de un intento de envío (criterios 7, 9 y 10). Si Notificaciones confirmó, queda "Enviada"
     * con la fecha y hora del envío. Si no, sigue "Pendiente" con la fecha y hora del intento fallido, salvo que ya
     * se hayan hecho el primer envío y todos los reintentos: entonces pasa a "No enviada".
     * @param confirmada true si Notificaciones confirmó la recepción
     * @param ahora fecha y hora del intento
     * @param maximoReintentos reintentos permitidos después del primer envío (3)
     */
    public void registrarIntento(boolean confirmada, Instant ahora, int maximoReintentos) {
        intentos++;
        fechaUltimoIntento = ahora;
        if (confirmada) {
            estado = ENVIADA;
            fechaEnvio = ahora;
        } else if (intentos > maximoReintentos) {
            estado = NO_ENVIADA;
        }
    }
}
