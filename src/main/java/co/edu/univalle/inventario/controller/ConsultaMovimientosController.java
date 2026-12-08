package co.edu.univalle.inventario.controller;

import co.edu.univalle.inventario.command.ConsultarMovimientosCommand;
import co.edu.univalle.inventario.dto.ErrorResponse;
import co.edu.univalle.inventario.dto.HistorialMovimientosDto;
import co.edu.univalle.inventario.service.ConsultaMovimientosService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoint de consulta del historial de movimientos de un artículo (HU_CUTIT_16). */
@RestController
@RequestMapping("/inventario/articulos")
@RequiredArgsConstructor
@Tag(name = "Movimientos de inventario")
public class ConsultaMovimientosController {

    private final ConsultaMovimientosService servicio;

    /**
     * Consulta la página pedida del historial de movimientos de un artículo.
     *
     * @param codigo Código del artículo, con formato XX-00000
     * @param fechaDesde Fecha desde opcional, en formato DD/MM/AAAA
     * @param fechaHasta Fecha hasta opcional, en formato DD/MM/AAAA
     * @param tipoMovimiento Tipo de movimiento opcional: "Ingreso" o "Salida"
     * @param pagina número de página opcional recibido como texto
     * @return el historial del artículo
     */
    @GetMapping("/{codigo}/movimientos")
    @Operation(summary = "Consultar el historial de movimientos de un artículo",
            description = "HU_CUTIT_16. Muestra los ingresos y salidas de un artículo, del más reciente al más "
                    + "antiguo, con su origen y su referencia. Los ingresos por compra incluyen proveedor y costo "
                    + "unitario en COP. Se puede filtrar por rango de fechas (extremos incluidos) y por tipo. "
                    + "Entrega páginas de 20 movimientos.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Consulta realizada, incluso si no hay movimientos",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = HistorialMovimientosDto.class))),
        @ApiResponse(responseCode = "400",
                description = "Código, fechas, rango de fechas o tipo de movimiento inválidos",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "404", description = "No existe un artículo con ese código",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = ErrorResponse.class)))
    })
    public HistorialMovimientosDto consultar(
            @Parameter(in = ParameterIn.PATH, description = "Código del artículo, con formato XX-00000 "
                    + "(prefijo MP, PT o AT, guion y 5 dígitos).", example = "MP-00001")
            @PathVariable("codigo") String codigo,
            @Parameter(in = ParameterIn.QUERY, description = "Fecha desde (opcional), formato DD/MM/AAAA. "
                    + "Incluye ese día.", example = "01/12/2026", schema = @Schema(type = "string"))
            @RequestParam(name = "fechaDesde", required = false) String fechaDesde,
            @Parameter(in = ParameterIn.QUERY, description = "Fecha hasta (opcional), formato DD/MM/AAAA. "
                    + "Incluye ese día.", example = "31/12/2026", schema = @Schema(type = "string"))
            @RequestParam(name = "fechaHasta", required = false) String fechaHasta,
            @Parameter(in = ParameterIn.QUERY, description = "Tipo de movimiento (opcional): Ingreso o Salida. "
                    + "Sin valor se incluyen ambos tipos.", example = "Ingreso", schema = @Schema(type = "string"))
            @RequestParam(name = "tipoMovimiento", required = false) String tipoMovimiento,
            @Parameter(in = ParameterIn.QUERY, description = "Número de página recibido como texto, desde 1. "
                    + "Si falta o no es un número entero positivo se usa la primera. Cada página tiene hasta 20 "
                    + "movimientos.", example = "1", schema = @Schema(type = "string"))
            @RequestParam(name = "pagina", required = false) String pagina) {
        return servicio.consultar(
                new ConsultarMovimientosCommand(codigo, fechaDesde, fechaHasta, tipoMovimiento, pagina));
    }
}
