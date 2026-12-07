package co.edu.univalle.inventario.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import co.edu.univalle.inventario.command.ConsultarStockBajoCommand;
import co.edu.univalle.inventario.dto.ConsultaStockBajoDto;
import co.edu.univalle.inventario.dto.ErrorResponse;
import co.edu.univalle.inventario.service.ConsultaStockBajoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import lombok.RequiredArgsConstructor;

/** Endpoint de consulta de artículos en stock bajo (HU_CUTIT_07). */
@RestController
@RequestMapping("/inventario/stock-bajo")
@RequiredArgsConstructor
public class ConsultaStockBajoController {

    private final ConsultaStockBajoService servicio;

    /**
     * Consulta los artículos cuyas existencias son estrictamente menores que su umbral mínimo.
     * @param tipos filtro opcional de uno o más tipos de artículo
     * @param pagina número de página, desde 1; si falta o no es válido se usa la 1
     * @return la página de artículos en stock bajo, o el mensaje correspondiente si no hay coincidencias
     */
    @GetMapping
    @Operation(summary = "Consultar artículos en stock bajo",
            description = "HU_07. Lista los artículos con existencias estrictamente menores a su umbral mínimo, "
                    + "ordenados por faltante descendente y nombre ascendente, en páginas de 20 registros.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Consulta realizada; lista vacía si no hay artículos",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = ConsultaStockBajoDto.class))),
        @ApiResponse(responseCode = "400", description = "Alguno de los tipos de artículo recibidos no es válido",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ConsultaStockBajoDto consultar(
            @Parameter(in = ParameterIn.QUERY,
                    description = "Tipo de artículo (opcional, múltiple): \"Materia prima\", "
                            + "\"Producto terminado\" o \"Artículo de terceros\"",
                    array = @ArraySchema(schema = @Schema(type = "string")))
            @RequestParam(name = "tipo", required = false) List<String> tipos,
            @Parameter(in = ParameterIn.QUERY,
                    description = "Número de página, desde 1 (20 artículos por página)",
                    example = "1", schema = @Schema(type = "string"))
            @RequestParam(name = "pagina", required = false) String pagina) {
        return servicio.consultar(new ConsultarStockBajoCommand(tipos, pagina));
    }
}
