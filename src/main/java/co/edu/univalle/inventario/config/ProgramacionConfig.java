package co.edu.univalle.inventario.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Activa las tareas programadas de la API (por ahora, el reintento de notificaciones de HU_CUTIT_17).
 */
@Configuration
@EnableScheduling
public class ProgramacionConfig {
}
