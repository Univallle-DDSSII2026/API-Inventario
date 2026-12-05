package co.edu.univalle.inventario.notificaciones;

/**
 * Evento de stock que Inventario reporta a Notificaciones.
 */
public enum EventoStock {
    /** El artículo quedó por debajo de su umbral mínimo: activa la alerta. */
    DETECTADA,
    /** El artículo volvió a tener existencias suficientes: resuelve la alerta. */
    REPUESTO
}
