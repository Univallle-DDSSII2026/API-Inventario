package co.edu.univalle.inventario.seguridad;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Límite de peticiones por consumidor en ventanas fijas de un minuto, en memoria (una sola instancia de la API).
 */
public class LimitadorPeticiones {

    private static final long VENTANA_MS = 60_000L;

    private final int limite;
    private final Clock reloj;
    private final Map<String, Ventana> ventanas = new ConcurrentHashMap<>();

    private record Ventana(long inicio, int peticiones) {
    }

    /**
     * Crea el limitador.
     * @param limite peticiones permitidas por minuto y por consumidor
     * @param reloj reloj que mide la ventana (se inyecta para poder probarlo)
     */
    public LimitadorPeticiones(int limite, Clock reloj) {
        this.limite = limite;
        this.reloj = reloj;
    }

    /**
     * Cuenta una petición del consumidor y dice si aún está dentro del límite.
     * @param consumidor nombre del consumidor dueño de la llave
     * @return segundos que debe esperar si superó el límite; 0 si la petición se permite
     */
    public long registrar(String consumidor) {
        long ahora = reloj.millis();
        Ventana ventana = ventanas.compute(consumidor, (clave, actual) -> {
            if (actual == null || ahora - actual.inicio() >= VENTANA_MS) {
                return new Ventana(ahora, 1);
            }
            return new Ventana(actual.inicio(), actual.peticiones() + 1);
        });
        if (ventana.peticiones() <= limite) {
            return 0;
        }
        long restanteMs = ventana.inicio() + VENTANA_MS - ahora;
        return Math.max(1, (restanteMs + 999) / 1000);
    }
}
