package co.edu.univalle.inventario.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import co.edu.univalle.inventario.command.RegistrarSalidaPedidoCommand;
import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.EstadoExistencias;
import co.edu.univalle.inventario.model.Movimiento;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.notificaciones.NotificadorSalidaStockBajo;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import co.edu.univalle.inventario.repository.MovimientoRepository;
import co.edu.univalle.inventario.validator.SalidaPedidoProductosTerminadosValidator;
import lombok.RequiredArgsConstructor;

/**
 * Procesa salidas por pedido de productos terminados y artículos de terceros con bloqueo ordenado
 * contra interbloqueos (HU_CUTIT_04).
 */
@Service
@RequiredArgsConstructor
public class SalidaPedidoProductosTerminadosService {

    private static final ZoneId ZONA_INVENTARIO = ZoneId.of("America/Bogota");
    private static final String MENSAJE_NINGUNA_REGISTRADA =
            "No se registró ninguna salida. Revise las líneas rechazadas";

    private final ArticuloRepository articuloRepository;
    private final MovimientoRepository movimientoRepository;
    private final SalidaPedidoProductosTerminadosValidator validator;
    private final NotificadorSalidaStockBajo notificador;

    /**
     * Valida la cabecera y procesa línea por línea las salidas de productos terminados solicitadas.
     *
     * @param comando datos de la solicitud de salida por pedido
     * @return resultado con el conteo de líneas aceptadas, mensaje y detalle de rechazos
     */
    @Transactional
    public ResultadoSalidaPedido registrar(RegistrarSalidaPedidoCommand comando) {
        return procesarPedido(comando, TipoArticulo.PRODUCTO_TERMINADO);
    }

    /**
     * Registra las salidas por pedido de artículos de terceros.
     *
     * @param comando datos de la solicitud de salida por pedido
     * @return resultado con el conteo de líneas aceptadas y sus rechazos
     */
    @Transactional
    public ResultadoSalidaPedido registrarArticulosTerceros(RegistrarSalidaPedidoCommand comando) {
        return procesarPedido(comando, TipoArticulo.ARTICULO_TERCEROS);
    }

    private ResultadoSalidaPedido procesarPedido(RegistrarSalidaPedidoCommand comando, TipoArticulo tipoEsperado) {
        validator.validarObligatoriosCabecera(comando.referenciaPedido(), comando.fecha());
        String referenciaPedido = validator.validarReferenciaPedido(comando.referenciaPedido());
        LocalDate fecha = validator.validarFecha(comando.fecha(), LocalDate.now(ZONA_INVENTARIO));
        validator.validarCantidadLineas(comando.lineas());

        Map<String, Integer> primeraLineaPorCodigo = new HashMap<>();
        Map<String, Articulo> articulosBloqueados =
                bloquearArticulosEnOrden(comando.lineas(), tipoEsperado, primeraLineaPorCodigo);
        List<String> lineasRechazadas = new ArrayList<>();
        UUID solicitudId = UUID.randomUUID();
        int aceptadas = 0;

        for (int indice = 0; indice < comando.lineas().size(); indice++) {
            int numeroLinea = indice + 1;
            RegistrarSalidaPedidoCommand.LineaSalidaPedido linea = comando.lineas().get(indice);
            LineaValidada validada;
            try {
                validada = validarLinea(numeroLinea, linea, articulosBloqueados, primeraLineaPorCodigo, tipoEsperado);
            } catch (SolicitudInvalidaException excepcion) {
                lineasRechazadas.add(excepcion.getMessage());
                continue;
            }
            Movimiento movimiento = Movimiento.salidaPedido(
                    validada.articulo(), validada.cantidad(), fecha, referenciaPedido, solicitudId);
            EstadoExistencias estadoAntes = validada.articulo().estadoExistencias();
            movimientoRepository.save(movimiento);
            validada.articulo().decrementarExistencias(validada.cantidad());
            // HU_CUTIT_17: avisa al supervisor si esta salida dejó el artículo en "Stock bajo".
            notificador.salidaRegistrada(validada.articulo(), estadoAntes, movimiento);
            aceptadas++;
        }

        String mensaje = aceptadas == 0
                ? MENSAJE_NINGUNA_REGISTRADA
                : "Salida registrada: %d línea(s) registrada(s) y %d línea(s) rechazada(s)"
                        .formatted(aceptadas, lineasRechazadas.size());
        return new ResultadoSalidaPedido(aceptadas, mensaje, List.copyOf(lineasRechazadas));
    }

    private Map<String, Articulo> bloquearArticulosEnOrden(
            List<RegistrarSalidaPedidoCommand.LineaSalidaPedido> lineas, TipoArticulo tipoEsperado,
            Map<String, Integer> primeraLineaPorCodigo) {
        Set<String> codigosOrdenados = new TreeSet<>();
        for (int indice = 0; indice < lineas.size(); indice++) {
            RegistrarSalidaPedidoCommand.LineaSalidaPedido linea = lineas.get(indice);
            if (linea == null || linea.codigo() == null) {
                continue;
            }
            try {
                int numeroLinea = indice + 1;
                String codigo = validator.validarCodigoLinea(numeroLinea, linea.codigo());
                codigosOrdenados.add(codigo);
                if (tipoEsperado == TipoArticulo.ARTICULO_TERCEROS) {
                    // En AT la primera aparición cuenta aunque la línea falle por otro campo.
                    primeraLineaPorCodigo.putIfAbsent(codigo, numeroLinea);
                }
            } catch (SolicitudInvalidaException ignored) {
                // Los códigos inválidos se reportan al evaluar cada línea en orden.
            }
        }

        Map<String, Articulo> bloqueados = new HashMap<>();
        for (String codigo : codigosOrdenados) {
            articuloRepository.findBloqueadoByCodigo(codigo)
                    .ifPresent(articulo -> bloqueados.put(codigo, articulo));
        }
        return bloqueados;
    }

    private LineaValidada validarLinea(
            int numeroLinea,
            RegistrarSalidaPedidoCommand.LineaSalidaPedido linea,
            Map<String, Articulo> articulosBloqueados,
            Map<String, Integer> primeraLineaPorCodigo, TipoArticulo tipoEsperado) {
        Object codigoCrudo = linea == null ? null : linea.codigo();
        String cantidadCruda = linea == null ? null : linea.cantidad();

        validator.validarObligatoriosLinea(numeroLinea, codigoCrudo, cantidadCruda);
        String codigo = validator.validarCodigoLinea(numeroLinea, codigoCrudo);
        Integer primeraLinea = primeraLineaPorCodigo.putIfAbsent(codigo, numeroLinea);

        Articulo articulo = validator.exigirArticuloExistente(
                numeroLinea, codigo, articulosBloqueados.get(codigo));
        validator.validarTipoLinea(numeroLinea, articulo, tipoEsperado);
        BigDecimal cantidad;
        if (tipoEsperado == TipoArticulo.ARTICULO_TERCEROS) {
            cantidad = validator.validarCantidadYExistenciasTerceros(numeroLinea, articulo, cantidadCruda);
        } else {
            cantidad = validator.validarCantidadLinea(numeroLinea, cantidadCruda);
            validator.validarExistenciasLinea(numeroLinea, articulo, cantidad);
        }
        if (primeraLinea != null && primeraLinea < numeroLinea) {
            validator.validarNoDuplicadoLinea(numeroLinea, codigo, primeraLinea);
        }
        return new LineaValidada(articulo, cantidad);
    }

    private record LineaValidada(Articulo articulo, BigDecimal cantidad) {
    }

    /**
     * Resultado interno del procesamiento de una solicitud de salida por pedido.
     *
     * @param aceptadas cantidad de líneas registradas exitosamente
     * @param mensaje mensaje principal según el criterio 8 o el criterio 9
     * @param lineasRechazadas detalle ordenado de las líneas rechazadas
     */
    public record ResultadoSalidaPedido(int aceptadas, String mensaje, List<String> lineasRechazadas) {
    }
}
