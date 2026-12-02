package co.edu.univalle.inventario.dto;

import java.util.List;

/**
 * Respuesta 400 cuando todas las líneas de la solicitud son rechazadas (HU_CUTIT_12, criterio 16).
 *
 * @param codigo código HTTP de la respuesta
 * @param mensaje mensaje principal de rechazo
 * @param lineasRechazadas mensajes de cada línea rechazada, en orden de aparición
 */
public record SalidaFabricacionRechazadaDto(int codigo, String mensaje, List<String> lineasRechazadas) {
}