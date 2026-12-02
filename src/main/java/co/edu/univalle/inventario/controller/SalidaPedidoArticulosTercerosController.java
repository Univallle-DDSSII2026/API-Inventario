package co.edu.univalle.inventario.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import co.edu.univalle.inventario.command.RegistrarSalidaPedidoCommand;
import co.edu.univalle.inventario.dto.ErrorResponse;
import co.edu.univalle.inventario.dto.RegistrarSalidaPedidoArticulosTercerosDto;
import co.edu.univalle.inventario.dto.SalidaPedidoRechazadaDto;
import co.edu.univalle.inventario.dto.SalidaPedidoRegistradaDto;
import co.edu.univalle.inventario.service.SalidaPedidoProductosTerminadosService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Controlador REST para registrar salidas por pedido de artículos de terceros (HU_05).
 */
@RestController
@RequestMapping("/inventario/salidas/pedidos/articulos-terceros")
@RequiredArgsConstructor
@Tag(name = "Salidas por pedido", description = "Registro de artículos entregados en pedidos")
public class SalidaPedidoArticulosTercerosController {

    private static final int HTTP_RECHAZO_TOTAL = 422;

    private final SalidaPedidoProductosTerminadosService salidaPedidoService;

    /**
     * Registra la salida por pedido de una o varias líneas de artículos de terceros.
     *
     * @param dto cuerpo de la solicitud con referencia del pedido, fecha y líneas
     * @return 201 con el resumen si al menos una línea fue registrada, o 422 si todas fueron rechazadas
     */
    @Operation(
            summary = "Registrar salida por pedido de artículos de terceros",
            description = "Valida la cabecera y procesa entre 1 y 50 líneas de artículos de terceros (HU_05).")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Salida registrada (total o parcialmente)",
                content = @Content(schema = @Schema(implementation = SalidaPedidoRegistradaDto.class))),
        @ApiResponse(responseCode = "400", description = "Cabecera o cuerpo de solicitud inválidos",
                content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "422", description = "Todas las líneas fueron rechazadas",
                content = @Content(schema = @Schema(implementation = SalidaPedidoRechazadaDto.class)))
    })
    @PostMapping
    public ResponseEntity<Object> registrar(
            @RequestBody(required = false) RegistrarSalidaPedidoArticulosTercerosDto dto) {
        List<RegistrarSalidaPedidoCommand.LineaSalidaPedido> lineas = null;
        if (dto != null && dto.lineas() != null) {
            lineas = dto.lineas().stream()
                    .map(linea -> linea == null
                            ? new RegistrarSalidaPedidoCommand.LineaSalidaPedido(null, null)
                            : new RegistrarSalidaPedidoCommand.LineaSalidaPedido(linea.codigo(), linea.cantidad()))
                    .toList();
        }
        RegistrarSalidaPedidoCommand comando = dto == null
                ? new RegistrarSalidaPedidoCommand(null, null, null)
                : new RegistrarSalidaPedidoCommand(dto.referenciaPedido(), dto.fecha(), lineas);

        SalidaPedidoProductosTerminadosService.ResultadoSalidaPedido resultado =
                salidaPedidoService.registrarArticulosTerceros(comando);
        if (resultado.aceptadas() == 0) {
            return ResponseEntity.status(HTTP_RECHAZO_TOTAL).body(new SalidaPedidoRechazadaDto(
                    HTTP_RECHAZO_TOTAL, resultado.mensaje(), resultado.lineasRechazadas()));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new SalidaPedidoRegistradaDto(resultado.mensaje(), resultado.lineasRechazadas()));
    }
}
