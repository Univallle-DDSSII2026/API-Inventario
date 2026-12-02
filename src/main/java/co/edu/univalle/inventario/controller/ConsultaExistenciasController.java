package co.edu.univalle.inventario.controller;

import co.edu.univalle.inventario.command.ConsultarExistenciasCommand;
import co.edu.univalle.inventario.dto.ConsultaExistenciasDto;
import co.edu.univalle.inventario.service.ConsultaExistenciasService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoint de consulta de existencias (HU_CUTIT_02). */
@RestController
@RequestMapping("/inventario/existencias")
@RequiredArgsConstructor
public class ConsultaExistenciasController {

    private final ConsultaExistenciasService servicio;

    /**
     * Consulta las existencias de los artículos cuyo código es igual al criterio o cuyo nombre lo contiene.
     * @param criterio Nombre o código del artículo (obligatorio, de 1 a 100 caracteres)
     * @param pagina número de página, desde 1; si falta o no es válido se usa la 1
     * @return la página de artículos, o un mensaje con la lista vacía si nada coincide
     */
    @GetMapping
    @Operation(summary = "Consultar las existencias de un artículo")
    @ApiResponse(responseCode = "200", description = "Consulta realizada; lista vacía si nada coincide")
    @ApiResponse(responseCode = "400", description = "Criterio de búsqueda vacío, muy largo o con caracteres no "
            + "permitidos")
    public ConsultaExistenciasDto consultar(
            @Parameter(description = "Nombre o código del artículo, de 1 a 100 caracteres", example = "acero")
            @RequestParam(name = "criterio", required = false) String criterio,
            @Parameter(description = "Número de página, desde 1 (20 artículos por página)", example = "1")
            @RequestParam(name = "pagina", required = false) String pagina) {
        return servicio.consultar(new ConsultarExistenciasCommand(criterio, pagina));
    }
}