package co.edu.univalle.inventario.service;

import co.edu.univalle.inventario.command.ConsultarExistenciasCommand;
import co.edu.univalle.inventario.dto.ConsultaExistenciasDto;
import co.edu.univalle.inventario.dto.ExistenciaArticuloDto;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.repository.ExistenciasRepository;
import co.edu.univalle.inventario.validator.ConsultaExistenciasValidator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Consulta de existencias de artículos (Service de la Logic Layer; HU_CUTIT_02).
 */
@Service
@RequiredArgsConstructor
public class ConsultaExistenciasService {

    private static final int TAMANO_PAGINA = 20;

    private final ExistenciasRepository existenciasRepository;
    private final ConsultaExistenciasValidator validator;

    /**
     * Valida el criterio, busca los artículos y arma la página pedida con 20 artículos como máximo.
     * @param command criterio y página recibidos
     * @return la página de artículos, o un mensaje con la lista vacía si nada coincide
     * @throws co.edu.univalle.inventario.exception.SolicitudInvalidaException si el criterio incumple los
     *         criterios 2 o 3
     */
    @Transactional(readOnly = true)
    public ConsultaExistenciasDto consultar(ConsultarExistenciasCommand command) {
        String criterio = validator.validarCriterio(command.criterio());
        int pagina = validator.validarPagina(command.pagina());

        Page<Articulo> resultado = existenciasRepository.buscar(criterio, PageRequest.of(pagina - 1, TAMANO_PAGINA));
        if (resultado.getTotalElements() == 0) {
            return new ConsultaExistenciasDto(
                    "No se encontraron artículos con el nombre o código " + criterio, List.of(), 1, 0);
        }
        List<ExistenciaArticuloDto> articulos = resultado.getContent().stream()
                .map(ExistenciaArticuloDto::de)
                .toList();
        return new ConsultaExistenciasDto(null, articulos, pagina, resultado.getTotalPages());
    }
}