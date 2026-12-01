package co.edu.univalle.inventario.seguridad;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Configuración de la seguridad de la API (variables de entorno API_KEYS y LIMITE_PETICIONES_MINUTO).
 *
 * @param apiKeys consumidores y sus llaves, con el formato {@code consumidor:llave,otro:llave}; vacío desactiva la
 *                seguridad
 * @param limitePorMinuto máximo de peticiones por minuto de cada consumidor
 */
@ConfigurationProperties(prefix = "seguridad")
public record SeguridadProperties(@DefaultValue("") String apiKeys, @DefaultValue("60") int limitePorMinuto) {
}
