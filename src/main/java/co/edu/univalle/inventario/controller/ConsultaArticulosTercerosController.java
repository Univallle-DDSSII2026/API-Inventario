package co.edu.univalle.inventario.controller;

import co.edu.univalle.inventario.command.ConsultarArticulosTercerosCommand;
import co.edu.univalle.inventario.dto.ConsultaArticulosTercerosDto;
import co.edu.univalle.inventario.dto.ErrorResponse;
import co.edu.univalle.inventario.service.ConsultaArticulosTercerosService;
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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Endpoint de consulta de artículos de terceros (HU_09). */
@RestController
@RequestMapping("/inventario/articulos-terceros")
@RequiredArgsConstructor
@Tag(name = "Artículos de inventario")
public class ConsultaArticulosTercerosController {

    private final ConsultaArticulosTercerosService servicio;

    /**
     * Consulta la página solicitada de artículos de terceros.
     * @param criterio texto de búsqueda opcional
     * @param pagina número de página opcional recibido como texto
     * @return la página de artículos de terceros
     */
    @GetMapping
    @Operation(summary = "Consultar el listado de artículos de terceros",
            description = "HU_09. Lista solo artículos de terceros, con o sin búsqueda. El código debe coincidir "
                    + "por completo o el nombre contener el criterio, sin distinguir mayúsculas de minúsculas. "
                    + "Ordena por nombre ascendente en páginas de 20 registros.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Consulta realizada, incluso si la página está vacía",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = ConsultaArticulosTercerosDto.class))),
        @ApiResponse(responseCode = "400",
                description = "El criterio de búsqueda no puede superar 100 caracteres o contiene caracteres "
                        + "no permitidos",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ConsultaArticulosTercerosDto consultar(
            @Parameter(in = ParameterIn.QUERY,
                    description = "Campo Buscar (CA1), opcional, de hasta 100 caracteres. Busca por código exacto "
                            + "o nombre parcial sin distinguir mayúsculas y minúsculas. Admite letras con o sin "
                            + "tilde, ñ, dígitos, espacios y los símbolos - . , / ( ) #.",
                    example = "Motosierra", schema = @Schema(type = "string", maxLength = 100))
            @RequestParam(name = "criterio", required = false) String criterio,
            @Parameter(in = ParameterIn.QUERY,
                    description = "Número de página recibido como texto, desde 1. Si falta o no es un número "
                            + "entero positivo se usa la primera página. Cada página contiene hasta 20 registros.",
                    example = "1", schema = @Schema(type = "string"))
            @RequestParam(name = "pagina", required = false) String pagina) {
        return servicio.consultar(new ConsultarArticulosTercerosCommand(criterio, pagina));
    }
}
