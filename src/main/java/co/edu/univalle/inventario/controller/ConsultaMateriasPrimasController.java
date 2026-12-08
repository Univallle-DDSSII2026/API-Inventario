package co.edu.univalle.inventario.controller;

import co.edu.univalle.inventario.command.ConsultarMateriasPrimasCommand;
import co.edu.univalle.inventario.dto.ConsultaMateriasPrimasDto;
import co.edu.univalle.inventario.dto.ErrorResponse;
import co.edu.univalle.inventario.service.ConsultaMateriasPrimasService;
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

/** Endpoint del listado de materias primas (HU_CUTIT_08). */
@RestController
@RequestMapping("/inventario/materias-primas")
@RequiredArgsConstructor
@Tag(name = "Artículos de inventario")
public class ConsultaMateriasPrimasController {

    private final ConsultaMateriasPrimasService servicio;

    /**
     * Consulta la página solicitada del listado de materias primas.
     * @param buscar texto de búsqueda opcional
     * @param pagina número de página opcional recibido como texto
     * @return la página de materias primas
     */
    @GetMapping
    @Operation(summary = "Consultar el listado de materias primas",
            description = "HU_08. Lista solo materias primas, con o sin búsqueda. El código debe coincidir por "
                    + "completo o el nombre contener el texto, sin distinguir mayúsculas de minúsculas. Ordena por "
                    + "nombre ascendente en páginas de 20 registros.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Consulta realizada, incluso si el listado está vacío",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = ConsultaMateriasPrimasDto.class))),
        @ApiResponse(responseCode = "400",
                description = "El criterio de búsqueda no puede superar 100 caracteres o contiene caracteres "
                        + "no permitidos",
                content = @Content(mediaType = "application/json",
                        schema = @Schema(implementation = ErrorResponse.class)))
    })
    public ConsultaMateriasPrimasDto consultar(
            @Parameter(in = ParameterIn.QUERY,
                    description = "Campo Buscar, opcional, de hasta 100 caracteres. Busca por código exacto o "
                            + "nombre parcial sin distinguir mayúsculas y minúsculas. Admite letras con o sin "
                            + "tilde, ñ, dígitos, espacios y los símbolos - . , / ( ) #.",
                    example = "acero", schema = @Schema(type = "string", maxLength = 100))
            @RequestParam(name = "buscar", required = false) String buscar,
            @Parameter(in = ParameterIn.QUERY,
                    description = "Número de página recibido como texto, desde 1. Si falta o no es un número "
                            + "entero positivo se usa la primera página. Cada página contiene hasta 20 registros.",
                    example = "1", schema = @Schema(type = "string"))
            @RequestParam(name = "pagina", required = false) String pagina) {
        return servicio.consultar(new ConsultarMateriasPrimasCommand(buscar, pagina));
    }
}