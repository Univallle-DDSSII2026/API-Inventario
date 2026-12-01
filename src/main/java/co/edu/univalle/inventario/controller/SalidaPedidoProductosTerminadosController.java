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
import co.edu.univalle.inventario.dto.RegistrarSalidaPedidoDto;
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
 * Controlador REST para registrar salidas por pedido de productos terminados (HU_CUTIT_04).
 */
@RestController
@RequestMapping("/inventario/salidas/pedidos/productos-terminados")
@RequiredArgsConstructor
@Tag(name = "Salidas por pedido", description = "Registro de salidas de productos terminados entregados en pedidos")
public class SalidaPedidoProductosTerminadosController {

    private final SalidaPedidoProductosTerminadosService salidaPedidoService;

    /**
     * Registra la salida por pedido de una o varias líneas de productos terminados.
     *
     * @param dto cuerpo de la solicitud con referencia del pedido, fecha y líneas
     * @return 201 con el resumen si al menos una línea fue registrada, o 400 si todas fueron rechazadas
     */
    @Operation(
            summary = "Registrar salida por pedido de productos terminados",
            description = "Valida la cabecera y procesa entre 1 y 50 líneas de productos terminados (HU_CUTIT_04).")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Salida registrada (total o parcialmente)",
                content = @Content(schema = @Schema(implementation = SalidaPedidoRegistradaDto.class))),
        @ApiResponse(responseCode = "400", description = "Cabecera inválida o todas las líneas rechazadas",
                content = @Content(schema = @Schema(
                        oneOf = {ErrorResponse.class, SalidaPedidoRechazadaDto.class})))
    })
    @PostMapping
    public ResponseEntity<Object> registrar(@RequestBody(required = false) RegistrarSalidaPedidoDto dto) {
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
                salidaPedidoService.registrar(comando);
        if (resultado.aceptadas() == 0) {
            return ResponseEntity.badRequest().body(new SalidaPedidoRechazadaDto(
                    HttpStatus.BAD_REQUEST.value(), resultado.mensaje(), resultado.lineasRechazadas()));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new SalidaPedidoRegistradaDto(resultado.mensaje(), resultado.lineasRechazadas()));
    }
}
