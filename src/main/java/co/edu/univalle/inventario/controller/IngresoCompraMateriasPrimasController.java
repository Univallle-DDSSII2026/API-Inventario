package co.edu.univalle.inventario.controller;

import co.edu.univalle.inventario.command.RegistrarIngresoCompraMateriasPrimasCommand;
import co.edu.univalle.inventario.dto.IngresoCompraMateriasPrimasRegistradoDto;
import co.edu.univalle.inventario.dto.RegistrarIngresoCompraMateriasPrimasDto;
import co.edu.univalle.inventario.service.IngresoCompraMateriasPrimasService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoint de registro de ingresos por compra de materias primas (HU_CUTIT_15).
 */
@RestController
@RequestMapping("/inventario/ingresos")
@RequiredArgsConstructor
public class IngresoCompraMateriasPrimasController {

    private final IngresoCompraMateriasPrimasService servicio;

    /**
     * Registra un ingreso por compra de materias primas.
     *
     * @param dto datos de la compra
     * @return confirmación con el saldo actualizado
     */
    @PostMapping("/compras/materias-primas")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Registrar ingreso por compra de materias primas")
    @ApiResponse(responseCode = "201", description = "Ingreso registrado")
    @ApiResponse(responseCode = "400", description = "Solicitud inválida")
    @ApiResponse(responseCode = "404", description = "Artículo inexistente")
    public IngresoCompraMateriasPrimasRegistradoDto registrar(
            @RequestBody(required = false) RegistrarIngresoCompraMateriasPrimasDto dto) {
        RegistrarIngresoCompraMateriasPrimasCommand comando = dto == null
                ? new RegistrarIngresoCompraMateriasPrimasCommand(null, null, null, null, null, null)
                : new RegistrarIngresoCompraMateriasPrimasCommand(dto.codigo(), dto.cantidad(), dto.fecha(),
                dto.numeroFactura(), dto.proveedor(), dto.costoUnitario());
        return new IngresoCompraMateriasPrimasRegistradoDto(servicio.registrar(comando));
    }
}