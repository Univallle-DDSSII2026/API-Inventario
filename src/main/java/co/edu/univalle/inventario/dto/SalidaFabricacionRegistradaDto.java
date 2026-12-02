package co.edu.univalle.inventario.dto;

import java.util.List;

/**
 * Respuesta 201 cuando al menos una línea de la salida por fabricación fue registrada (HU_CUTIT_12, criterio 15).
 *
 * @param mensaje resumen con el total de líneas registradas y rechazadas
 * @param lineasRechazadas mensajes de cada línea rechazada, en orden de aparición
 */
public record SalidaFabricacionRegistradaDto(String mensaje, List<String> lineasRechazadas) {
}