package co.edu.univalle.inventario.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import co.edu.univalle.inventario.command.RegistrarSalidaFabricacionCommand;
import co.edu.univalle.inventario.command.RegistrarSalidaFabricacionCommand.LineaSalidaFabricacion;
import co.edu.univalle.inventario.dto.ErrorResponse;
import co.edu.univalle.inventario.dto.RegistrarSalidaFabricacionDto;
import co.edu.univalle.inventario.dto.SalidaFabricacionRechazadaDto;
import co.edu.univalle.inventario.dto.SalidaFabricacionRegistradaDto;
import co.edu.univalle.inventario.service.SalidaFabricacionService;
import co.edu.univalle.inventario.service.SalidaFabricacionService.ResultadoSalidaFabricacion;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * Controlador REST para registrar la salida de insumos usados en una fabricación (HU_CUTIT_12).
 */
@RestController
@RequestMapping("/inventario/salidas/fabricacion")
@RequiredArgsConstructor
@Tag(name = "Salidas por fabricación", description = "Registro de salidas de insumos consumidos en una fabricación")
public class SalidaFabricacionController {

    private final SalidaFabricacionService salidaFabricacionService;

    /**
     * Registra la salida de una o varias líneas de materias primas o artículos de terceros.
     *
     * @param dto cuerpo de la solicitud con referencia de fabricación, fecha y líneas
     * @return 201 con el resumen si al menos una línea fue registrada, o 400 si todas fueron rechazadas
     */
    @Operation(
            summary = "Registrar salida de insumos de fabricación",
            description = "Valida la cabecera y procesa entre 1 y 50 líneas de insumos (HU_CUTIT_12).")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Salida registrada (total o parcialmente)",
                content = @Content(schema = @Schema(implementation = SalidaFabricacionRegistradaDto.class))),
        @ApiResponse(responseCode = "400", description = "Cabecera inválida o todas las líneas rechazadas",
                content = @Content(schema = @Schema(
                        oneOf = {ErrorResponse.class, SalidaFabricacionRechazadaDto.class})))
    })
    @PostMapping
    public ResponseEntity<Object> registrar(@RequestBody(required = false) RegistrarSalidaFabricacionDto dto) {
        List<LineaSalidaFabricacion> lineas = null;
        if (dto != null && dto.lineas() != null) {
            lineas = dto.lineas().stream()
                    .map(linea -> linea == null
                            ? new LineaSalidaFabricacion(null, null)
                            : new LineaSalidaFabricacion(linea.codigo(), linea.cantidad()))
                    .toList();
        }
        RegistrarSalidaFabricacionCommand comando = dto == null
                ? new RegistrarSalidaFabricacionCommand(null, null, null)
                : new RegistrarSalidaFabricacionCommand(dto.referenciaFabricacion(), dto.fecha(), lineas);

        ResultadoSalidaFabricacion resultado = salidaFabricacionService.registrar(comando);
        if (resultado.aceptadas() == 0) {
            return ResponseEntity.badRequest().body(new SalidaFabricacionRechazadaDto(
                    HttpStatus.BAD_REQUEST.value(), resultado.mensaje(), resultado.lineasRechazadas()));
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new SalidaFabricacionRegistradaDto(resultado.mensaje(), resultado.lineasRechazadas()));
    }
}