package co.edu.univalle.inventario.dto;

import co.edu.univalle.inventario.model.Movimiento;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;

/**
 * Una fila del historial de movimientos de un artículo (HU_CUTIT_16, criterios 6 y 12).
 *
 * @param fecha fecha del movimiento en formato DD/MM/AAAA
 * @param tipo "Ingreso" o "Salida"
 * @param origen "Fabricación", "Compra" o "Pedido"
 * @param referencia referencia de fabricación, número de factura u orden de compra, o referencia del pedido
 * @param cantidad cantidad registrada, sin redondear y sin ceros sobrantes
 * @param proveedor proveedor de la compra; null en los demás movimientos
 * @param costoUnitario costo unitario en COP con 2 decimales; null en los demás movimientos
 */
public record MovimientoHistorialDto(
        @Schema(example = "02/12/2026") String fecha,
        @Schema(example = "Ingreso") String tipo,
        @Schema(example = "Compra") String origen,
        @Schema(example = "FAC-2026-001") String referencia,
        @Schema(example = "12.5") BigDecimal cantidad,
        @Schema(example = "Aceros del Valle S.A.") String proveedor,
        @Schema(example = "8500.50") BigDecimal costoUnitario) {

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /**
     * Convierte un movimiento en una fila del historial. La cantidad nunca se redondea: las materias primas admiten
     * decimales y el historial debe mostrar exactamente lo que se registró.
     *
     * @param movimiento entidad del Model
     * @return la fila lista para entregar al cliente
     */
    public static MovimientoHistorialDto de(Movimiento movimiento) {
        BigDecimal costo = movimiento.getCostoUnitario() == null
                ? null
                : movimiento.getCostoUnitario().setScale(2, RoundingMode.HALF_UP);
        return new MovimientoHistorialDto(
                movimiento.getFecha().format(FORMATO_FECHA),
                movimiento.getTipo(),
                movimiento.getOrigen(),
                movimiento.getReferencia(),
                sinCerosSobrantes(movimiento.getCantidad()),
                movimiento.getProveedor(),
                costo);
    }

    private static BigDecimal sinCerosSobrantes(BigDecimal valor) {
        BigDecimal limpio = valor.stripTrailingZeros();
        return limpio.scale() < 0 ? limpio.setScale(0) : limpio;
    }
}
