package co.edu.univalle.inventario;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * API de Inventario (Equipo 4): arquetipo básico del Sprint 0.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class InventarioApplication {

    /**
     * Punto de entrada de la aplicación.
     * @param args argumentos de línea de comandos
     */
    public static void main(String[] args) {
        SpringApplication.run(InventarioApplication.class, args);
    }
}