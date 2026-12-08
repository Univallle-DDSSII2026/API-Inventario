package co.edu.univalle.inventario.notificaciones;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Reglas de reintento del envío de notificaciones (HU_CUTIT_17, criterio 8). Los valores por defecto son los de la
 * HU y no hace falta definirlos; solo existen como propiedades para poder acortarlos en las pruebas.
 *
 * @param maximo reintentos después del primer envío
 * @param intervaloSegundos segundos entre un intento y el siguiente (300 = 5 minutos)
 * @param revisionSegundos cada cuántos segundos se buscan las notificaciones que ya pueden reintentarse
 */
@ConfigurationProperties(prefix = "notificaciones.reintentos")
public record ReintentosProperties(@DefaultValue("3") int maximo, @DefaultValue("300") int intervaloSegundos,
                                   @DefaultValue("10") int revisionSegundos) {
}
