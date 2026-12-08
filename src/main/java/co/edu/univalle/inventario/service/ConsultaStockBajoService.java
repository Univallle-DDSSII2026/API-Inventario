package co.edu.univalle.inventario.service;

import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import co.edu.univalle.inventario.command.ConsultarStockBajoCommand;
import co.edu.univalle.inventario.dto.ArticuloStockBajoDto;
import co.edu.univalle.inventario.dto.ConsultaStockBajoDto;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.repository.ExistenciasRepository;
import co.edu.univalle.inventario.validator.ConsultaStockBajoValidator;
import lombok.RequiredArgsConstructor;

/**
 * Consulta paginada de artículos en stock bajo (Service de la Logic Layer; HU_CUTIT_07).
 */
@Service
@RequiredArgsConstructor
public class ConsultaStockBajoService {

    private static final int TAMANO_PAGINA = 20;
    private static final String MENSAJE_SIN_RESULTADOS =
            "No hay artículos con existencias por debajo de su umbral mínimo";

    private final ExistenciasRepository existenciasRepository;
    private final ConsultaStockBajoValidator validator;

    /**
     * Valida los filtros y consulta la página pedida de artículos con existencias menores a su umbral mínimo.
     * @param command tipos de artículo opcionales y página recibidos
     * @return la página de artículos en stock bajo, o el mensaje correspondiente si no hay resultados
     * @throws co.edu.univalle.inventario.exception.SolicitudInvalidaException si algún tipo de artículo no es válido
     */
    @Transactional(readOnly = true)
    public ConsultaStockBajoDto consultar(ConsultarStockBajoCommand command) {
        Set<TipoArticulo> tipos = validator.validarTipos(command.tipos());
        int pagina = validator.validarPagina(command.pagina());

        Page<Articulo> resultado = existenciasRepository.buscarEnStockBajo(
                tipos, PageRequest.of(pagina - 1, TAMANO_PAGINA));
        if (resultado.getTotalElements() == 0) {
            return new ConsultaStockBajoDto(MENSAJE_SIN_RESULTADOS, List.of(), 1, 0);
        }
        List<ArticuloStockBajoDto> articulos = resultado.getContent().stream()
                .map(ArticuloStockBajoDto::de)
                .toList();
        return new ConsultaStockBajoDto(null, articulos, pagina, resultado.getTotalPages());
    }
}
