package co.edu.univalle.inventario.command;

import java.util.List;

/**
 * Datos de entrada para registrar la salida de insumos usados en una fabricación (HU_CUTIT_12).
 *
 * @param referenciaFabricacion referencia de fabricación
 * @param fecha fecha de la salida
 * @param lineas lista de líneas solicitadas
 */
public record RegistrarSalidaFabricacionCommand(
        Object referenciaFabricacion,
        Object fecha,
        List<LineaSalidaFabricacion> lineas) {

    /**
     * Línea individual dentro de una solicitud de salida por fabricación.
     *
     * @param codigo código del insumo solicitado
     * @param cantidad cantidad solicitada como texto para validación exacta
     */
    public record LineaSalidaFabricacion(Object codigo, String cantidad) {
    }
}