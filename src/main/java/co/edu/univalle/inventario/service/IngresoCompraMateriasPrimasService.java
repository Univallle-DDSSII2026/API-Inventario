package co.edu.univalle.inventario.service;

import co.edu.univalle.inventario.command.RegistrarIngresoCompraMateriasPrimasCommand;
import co.edu.univalle.inventario.exception.ArticuloNoEncontradoException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.EstadoExistencias;
import co.edu.univalle.inventario.model.Movimiento;
import co.edu.univalle.inventario.notificaciones.NotificadorStock;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import co.edu.univalle.inventario.repository.MovimientoRepository;
import co.edu.univalle.inventario.validator.IngresoCompraMateriasPrimasValidator;
import co.edu.univalle.inventario.validator.IngresoCompraTercerosValidator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registra el movimiento de compra de materias primas y actualiza las existencias en una misma transacción.
 */
@Service
@RequiredArgsConstructor
public class IngresoCompraMateriasPrimasService {

    private static final ZoneId ZONA_INVENTARIO = ZoneId.of("America/Bogota");

    private final ArticuloRepository articuloRepository;
    private final MovimientoRepository movimientoRepository;
    private final IngresoCompraMateriasPrimasValidator validator;
    private final IngresoCompraTercerosValidator compraValidator;
    private final NotificadorStock notificadorStock;

    /**
     * Valida y registra un ingreso por compra de materias primas (HU_CUTIT_15).
     *
     * @param command datos enviados por el encargado de compras
     * @return mensaje de confirmación del ingreso con el saldo actualizado
     */
    @Transactional
    public String registrar(RegistrarIngresoCompraMateriasPrimasCommand command) {
        compraValidator.validarObligatorios(command.codigo(), command.cantidad(), command.fecha(),
                command.numeroFactura(), command.proveedor(), command.costoUnitario());
        String codigo = compraValidator.validarCodigo(command.codigo());
        Articulo articulo = articuloRepository.findBloqueadoByCodigo(codigo)
                .orElseThrow(() -> new ArticuloNoEncontradoException(codigo));
        validator.validarTipo(articulo);
        BigDecimal cantidad = validator.validarCantidad(articulo, command.cantidad());
        LocalDate fecha = compraValidator.validarFecha(command.fecha(), LocalDate.now(ZONA_INVENTARIO));
        String numeroFactura = compraValidator.validarNumeroFactura(command.numeroFactura());
        String proveedor = compraValidator.validarProveedor(command.proveedor());
        BigDecimal costoUnitario = compraValidator.validarCostoUnitario(command.costoUnitario());

        compraValidator.validarRepresentabilidad(cantidad);
        compraValidator.validarRepresentabilidad(costoUnitario);
        BigDecimal saldoResultante = articulo.getExistencias().add(cantidad);
        compraValidator.validarRepresentabilidad(saldoResultante);

        EstadoExistencias estadoAntes = articulo.estadoExistencias();
        movimientoRepository.save(Movimiento.ingresoCompra(
                articulo, cantidad, fecha, numeroFactura, proveedor, costoUnitario));
        articulo.incrementarExistencias(cantidad);
        notificadorStock.notificarReposicion(articulo, estadoAntes);
        return "Ingreso registrado: %s de %s – %s. Existencias actuales: %s".formatted(
                cantidad.toPlainString(), codigo, articulo.getNombre(), formatearSaldo(saldoResultante));
    }

    private static String formatearSaldo(BigDecimal saldo) {
        return saldo.stripTrailingZeros().toPlainString();
    }
}
