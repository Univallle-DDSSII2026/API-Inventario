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

import co.edu.univalle.inventario.command.RegistrarSalidaFabricacionCommand;
import co.edu.univalle.inventario.command.RegistrarSalidaFabricacionCommand.LineaSalidaFabricacion;
import co.edu.univalle.inventario.exception.SolicitudInvalidaException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.EstadoExistencias;
import co.edu.univalle.inventario.model.Movimiento;
import co.edu.univalle.inventario.notificaciones.NotificadorSalidaStockBajo;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import co.edu.univalle.inventario.repository.MovimientoRepository;
import co.edu.univalle.inventario.validator.SalidaFabricacionValidator;
import lombok.RequiredArgsConstructor;

/**
 * Registra la salida de insumos (materias primas y artículos de terceros) usados en una fabricación, con éxito
 * parcial por línea y bloqueo de los artículos en orden alfabético para evitar interbloqueos (HU_CUTIT_12).
 */
@Service
@RequiredArgsConstructor
public class SalidaFabricacionService {

    private static final ZoneId ZONA_INVENTARIO = ZoneId.of("America/Bogota");
    private static final String MENSAJE_NINGUNA_REGISTRADA =
            "No se registró ninguna salida. Revise las líneas rechazadas";

    private final ArticuloRepository articuloRepository;
    private final MovimientoRepository movimientoRepository;
    private final SalidaFabricacionValidator validator;
    private final NotificadorSalidaStockBajo notificador;

    /**
     * Valida la cabecera y procesa línea por línea la salida de insumos solicitada.
     *
     * @param comando datos de la solicitud de salida por fabricación
     * @return resultado con el conteo de líneas aceptadas, el mensaje y el detalle de los rechazos
     */
    @Transactional
    public ResultadoSalidaFabricacion registrar(RegistrarSalidaFabricacionCommand comando) {
        validator.validarObligatoriosCabecera(comando.referenciaFabricacion(), comando.fecha());
        LocalDate fecha = validator.validarFecha(comando.fecha(), LocalDate.now(ZONA_INVENTARIO));
        String referencia = validator.validarReferencia(comando.referenciaFabricacion());
        validator.validarCantidadLineas(comando.lineas());

        List<LineaSalidaFabricacion> lineas = comando.lineas();
        Map<String, Articulo> articulos = bloquearArticulos(lineas);
        Map<String, Integer> primeraLineaPorCodigo = new HashMap<>();
        List<String> rechazadas = new ArrayList<>();
        UUID solicitudId = UUID.randomUUID();
        int aceptadas = 0;

        for (int indice = 0; indice < lineas.size(); indice++) {
            try {
                LineaValidada validada = validarLinea(indice + 1, lineas.get(indice), articulos,
                        primeraLineaPorCodigo);
                Movimiento salida = Movimiento.salidaFabricacion(
                        validada.articulo(), validada.cantidad(), fecha, referencia, solicitudId);
                EstadoExistencias estadoAntes = validada.articulo().estadoExistencias();
                movimientoRepository.save(salida);
                validada.articulo().decrementarExistencias(validada.cantidad());
                // HU_CUTIT_17: avisa al supervisor si esta salida dejó el artículo en "Stock bajo".
                notificador.salidaRegistrada(validada.articulo(), estadoAntes, salida);
                aceptadas++;
            } catch (SolicitudInvalidaException excepcion) {
                rechazadas.add(excepcion.getMessage());
            }
        }

        String mensaje = aceptadas == 0
                ? MENSAJE_NINGUNA_REGISTRADA
                : "Salida registrada: %d línea(s) registrada(s) y %d línea(s) rechazada(s)"
                        .formatted(aceptadas, rechazadas.size());
        return new ResultadoSalidaFabricacion(aceptadas, mensaje, List.copyOf(rechazadas));
    }

    private Map<String, Articulo> bloquearArticulos(List<LineaSalidaFabricacion> lineas) {
        Set<String> codigos = new TreeSet<>();
        for (int indice = 0; indice < lineas.size(); indice++) {
            LineaSalidaFabricacion linea = lineas.get(indice);
            if (linea == null || linea.codigo() == null) {
                continue;
            }
            try {
                codigos.add(validator.validarCodigoLinea(indice + 1, linea.codigo()));
            } catch (SolicitudInvalidaException ignorada) {
                // Un código inválido se reporta al evaluar su propia línea.
            }
        }
        Map<String, Articulo> bloqueados = new HashMap<>();
        for (String codigo : codigos) {
            articuloRepository.findBloqueadoByCodigo(codigo)
                    .ifPresent(articulo -> bloqueados.put(codigo, articulo));
        }
        return bloqueados;
    }

    private LineaValidada validarLinea(int numeroLinea, LineaSalidaFabricacion linea,
            Map<String, Articulo> articulos, Map<String, Integer> primeraLineaPorCodigo) {
        Object codigoCrudo = linea == null ? null : linea.codigo();
        String cantidadCruda = linea == null ? null : linea.cantidad();

        validator.validarObligatoriosLinea(numeroLinea, codigoCrudo, cantidadCruda);
        String codigo = validator.validarCodigoLinea(numeroLinea, codigoCrudo);
        Integer lineaPrevia = primeraLineaPorCodigo.putIfAbsent(codigo, numeroLinea);

        Articulo articulo = validator.exigirArticuloExistente(numeroLinea, codigo, articulos.get(codigo));
        validator.validarTipoLinea(numeroLinea, articulo);
        validator.validarNoDuplicadoLinea(numeroLinea, codigo, lineaPrevia);
        BigDecimal cantidad = validator.validarCantidadLinea(numeroLinea, articulo, cantidadCruda);
        validator.validarExistenciasLinea(numeroLinea, articulo, cantidad);
        return new LineaValidada(articulo, cantidad);
    }

    private record LineaValidada(Articulo articulo, BigDecimal cantidad) {
    }

    /**
     * Resultado interno del procesamiento de una solicitud de salida por fabricación.
     *
     * @param aceptadas cantidad de líneas registradas
     * @param mensaje mensaje principal según el criterio 15 o el criterio 16
     * @param lineasRechazadas detalle ordenado de las líneas rechazadas
     */
    public record ResultadoSalidaFabricacion(int aceptadas, String mensaje, List<String> lineasRechazadas) {
    }
}