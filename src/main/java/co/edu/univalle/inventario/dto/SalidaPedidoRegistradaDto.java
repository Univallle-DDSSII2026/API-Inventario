package co.edu.univalle.inventario.dto;

import java.util.List;

/**
 * Respuesta 201 cuando al menos una línea de la salida por pedido fue registrada (HU_CUTIT_04, criterio 8).
 *
 * @param mensaje resumen con el total de líneas registradas y rechazadas
 * @param lineasRechazadas mensajes de cada línea rechazada, en orden de aparición
 */
public record SalidaPedidoRegistradaDto(String mensaje, List<String> lineasRechazadas) {
}
