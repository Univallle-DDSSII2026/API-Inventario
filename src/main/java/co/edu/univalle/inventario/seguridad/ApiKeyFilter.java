package co.edu.univalle.inventario.seguridad;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Exige la cabecera {@code X-API-Key} y limita las peticiones por minuto de cada consumidor. Si no hay llaves
 * configuradas (API_KEYS vacía) la seguridad queda desactivada: es lo que ocurre en las pruebas y en local.
 * Las respuestas de error usan el mismo cuerpo {@code {codigo, mensaje}} del resto de la API.
 */
@Slf4j
@Component
public class ApiKeyFilter extends OncePerRequestFilter {

    /** Cabecera donde el consumidor envía su llave. */
    public static final String CABECERA = "X-API-Key";

    static final String MENSAJE_401 = "API Key ausente o inválida";
    static final String MENSAJE_429 = "Superó el límite de peticiones por minuto";

    private static final List<String> RUTAS_PUBLICAS = List.of(
            "/actuator/health", "/swagger-ui", "/v3/api-docs",
            // Callback de Notificaciones: se autentica con la firma HMAC de la entrega, no con API Key.
            "/webhooks/notificaciones");

    private final Map<String, String> llaves;
    private final LimitadorPeticiones limitador;

    /**
     * Crea el filtro a partir de la configuración de la aplicación.
     * @param propiedades llaves y límite configurados
     */
    @Autowired
    public ApiKeyFilter(SeguridadProperties propiedades) {
        this(propiedades, Clock.systemUTC());
    }

    /**
     * Crea el filtro con un reloj dado (para las pruebas del límite).
     * @param propiedades llaves y límite configurados
     * @param reloj reloj que mide la ventana del límite
     */
    ApiKeyFilter(SeguridadProperties propiedades, Clock reloj) {
        this.llaves = interpretar(propiedades.apiKeys());
        this.limitador = new LimitadorPeticiones(propiedades.limitePorMinuto(), reloj);
        if (llaves.isEmpty()) {
            log.warn("API_KEYS está vacía: la API responde SIN autenticación ni límite de peticiones");
        } else {
            log.info("Seguridad activa: {} consumidor(es), límite de {} peticiones por minuto cada uno",
                    llaves.size(), propiedades.limitePorMinuto());
        }
    }

    /**
     * Convierte {@code consumidor:llave,otro:llave} en un mapa consumidor → llave.
     * @param configuracion texto de la variable API_KEYS
     * @return consumidores con su llave; vacío si no hay configuración
     */
    static Map<String, String> interpretar(String configuracion) {
        Map<String, String> resultado = new LinkedHashMap<>();
        if (configuracion == null || configuracion.isBlank()) {
            return resultado;
        }
        for (String par : configuracion.split(",")) {
            int separador = par.indexOf(':');
            String consumidor = separador < 0 ? "" : par.substring(0, separador).trim();
            String llave = separador < 0 ? "" : par.substring(separador + 1).trim();
            if (consumidor.isEmpty() || llave.isEmpty()) {
                throw new IllegalStateException("API_KEYS debe tener el formato consumidor:llave,consumidor:llave");
            }
            resultado.put(consumidor, llave);
        }
        return resultado;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (llaves.isEmpty()) {
            return true;
        }
        String ruta = request.getRequestURI();
        return RUTAS_PUBLICAS.stream().anyMatch(ruta::startsWith);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain cadena)
            throws ServletException, IOException {
        String consumidor = identificar(request.getHeader(CABECERA));
        if (consumidor == null) {
            responder(response, HttpServletResponse.SC_UNAUTHORIZED, MENSAJE_401);
            return;
        }
        long espera = limitador.registrar(consumidor);
        if (espera > 0) {
            response.setHeader("Retry-After", String.valueOf(espera));
            responder(response, 429, MENSAJE_429);
            return;
        }
        cadena.doFilter(request, response);
    }

    private String identificar(String llaveRecibida) {
        if (llaveRecibida == null || llaveRecibida.isBlank()) {
            return null;
        }
        byte[] recibida = llaveRecibida.getBytes(StandardCharsets.UTF_8);
        String encontrado = null;
        for (Map.Entry<String, String> entrada : llaves.entrySet()) {
            // Comparación en tiempo constante y sin cortar el recorrido, para no revelar la llave por el tiempo.
            if (MessageDigest.isEqual(recibida, entrada.getValue().getBytes(StandardCharsets.UTF_8))) {
                encontrado = entrada.getKey();
            }
        }
        return encontrado;
    }

    private void responder(HttpServletResponse response, int estado, String mensaje) throws IOException {
        response.setStatus(estado);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"codigo\":" + estado + ",\"mensaje\":\"" + mensaje + "\"}");
    }
}
