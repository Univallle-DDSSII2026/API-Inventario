package co.edu.univalle.inventario.notificaciones;

/**
 * Punto de enganche para reaccionar a una notificación entregada por el callback. Para atender un tipo nuevo, cree un
 * {@code @Component} que implemente esta interfaz: todos los manejadores registrados reciben cada notificación, así
 * que el suyo debe ignorar los tipos que no le interesan.
 *
 * <p>Si lanza una excepción la entrega responde 500 y Notificaciones la reintenta (cada 5 minutos, hasta 3 veces),
 * por eso el manejador debe poder ejecutarse más de una vez con la misma notificación sin duplicar efectos.
 */
public interface ManejadorNotificacion {

    /**
     * Atiende una notificación ya verificada y sin repetir.
     *
     * @param notificacion notificación entregada
     */
    void manejar(NotificacionEntregada notificacion);
}
