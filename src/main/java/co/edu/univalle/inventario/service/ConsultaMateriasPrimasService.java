package co.edu.univalle.inventario.service;

import co.edu.univalle.inventario.command.ConsultarMateriasPrimasCommand;
import co.edu.univalle.inventario.dto.ConsultaMateriasPrimasDto;
import co.edu.univalle.inventario.dto.ExistenciaMateriaPrimaDto;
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

/**
 * Consulta paginada del listado de materias primas (Service de la Logic Layer; HU_CUTIT_08). Reutiliza el validator
 * de la consulta de artículos de terceros (HU_CUTIT_09): el campo de búsqueda opcional y la página siguen las mismas
 * reglas y mensajes.
 */
@Service
@RequiredArgsConstructor
public class ConsultaMateriasPrimasService {

    private static final int TAMANO_PAGINA = 20;

    private final ExistenciasRepository existenciasRepository;
    private final ConsultaArticulosTercerosValidator validator;

    /**
     * Valida el texto de búsqueda y consulta la página de materias primas.
     * @param command texto de búsqueda y página recibidos
     * @return la página pedida, o el mensaje correspondiente con la lista vacía si no hay materias primas
     * @throws co.edu.univalle.inventario.exception.SolicitudInvalidaException si el texto supera 100 caracteres o
     *         tiene caracteres no permitidos
     */
    @Transactional(readOnly = true)
    public ConsultaMateriasPrimasDto consultar(ConsultarMateriasPrimasCommand command) {
        String buscar = validator.validarCriterio(command.buscar());
        int pagina = validator.validarPagina(command.pagina());

        Page<Articulo> resultado = existenciasRepository.buscarPorTipo(
                TipoArticulo.MATERIA_PRIMA, buscar, PageRequest.of(pagina - 1, TAMANO_PAGINA));
        if (resultado.getTotalElements() == 0) {
            String mensaje = buscar == null
                    ? "No hay materias primas registradas"
                    : "No se encontraron materias primas con " + buscar;
            return new ConsultaMateriasPrimasDto(mensaje, List.of(), 1, 0);
        }
        List<ExistenciaMateriaPrimaDto> materiasPrimas = resultado.getContent().stream()
                .map(ExistenciaMateriaPrimaDto::de)
                .toList();
        return new ConsultaMateriasPrimasDto(null, materiasPrimas, pagina, resultado.getTotalPages());
    }
}