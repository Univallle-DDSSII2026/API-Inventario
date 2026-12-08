package co.edu.univalle.inventario.service;

import co.edu.univalle.inventario.command.ConsultarArticulosTercerosCommand;
import co.edu.univalle.inventario.dto.ConsultaArticulosTercerosDto;
import co.edu.univalle.inventario.dto.ExistenciaArticuloTercerosDto;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.repository.ExistenciasRepository;
import co.edu.univalle.inventario.validator.ConsultaArticulosTercerosValidator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Consulta paginada de existencias de artículos de terceros (HU_09). */
@Service
@RequiredArgsConstructor
public class ConsultaArticulosTercerosService {

    private static final int TAMANO_PAGINA = 20;

    private final ExistenciasRepository existenciasRepository;
    private final ConsultaArticulosTercerosValidator validator;

    /**
     * Valida el criterio y consulta la página de artículos de terceros.
     * @param command criterio y página recibidos
     * @return la página pedida o el mensaje correspondiente si el total de elementos es cero
     * @throws co.edu.univalle.inventario.exception.SolicitudInvalidaException si el criterio es inválido
     */
    @Transactional(readOnly = true)
    public ConsultaArticulosTercerosDto consultar(ConsultarArticulosTercerosCommand command) {
        String criterio = validator.validarCriterio(command.criterio());
        int pagina = validator.validarPagina(command.pagina());

        PageRequest solicitudPagina = PageRequest.of(pagina - 1, TAMANO_PAGINA);
        Page<Articulo> resultado = existenciasRepository.buscarPorTipo(
                TipoArticulo.ARTICULO_TERCEROS, criterio, solicitudPagina);
        if (resultado.getTotalElements() == 0) {
            String mensaje = criterio == null
                    ? "No hay artículos de terceros registrados"
                    : "No se encontraron artículos de terceros con " + criterio;
            return new ConsultaArticulosTercerosDto(mensaje, List.of(), 1, 0);
        }

        List<ExistenciaArticuloTercerosDto> articulos = resultado.getContent().stream()
                .map(ExistenciaArticuloTercerosDto::de)
                .toList();
        return new ConsultaArticulosTercerosDto(null, articulos, pagina, resultado.getTotalPages());
    }
}
