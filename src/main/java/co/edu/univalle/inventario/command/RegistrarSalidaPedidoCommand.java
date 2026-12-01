package co.edu.univalle.inventario.command;

import java.util.List;

/**
 * Datos de entrada para registrar salidas por pedido de productos terminados (HU_CUTIT_04).
 *
 * @param referenciaPedido referencia del pedido o backorder
 * @param fecha fecha de la salida
 * @param lineas lista de líneas solicitadas
 */
public record RegistrarSalidaPedidoCommand(
        Object referenciaPedido,
        Object fecha,
        List<LineaSalidaPedido> lineas) {

    /**
     * Línea individual dentro de una solicitud de salida por pedido.
     *
     * @param codigo código del artículo solicitado
     * @param cantidad cantidad solicitada como texto para validación exacta
     */
    public record LineaSalidaPedido(Object codigo, String cantidad) {
    }
}
