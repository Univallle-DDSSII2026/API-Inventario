package co.edu.univalle.inventario.dto;

import java.util.List;

/**
 * Respuesta del listado de materias primas (View Layer, HU_CUTIT_08, criterios 3, 6 y 7).
 *
 * @param mensaje "No hay materias primas registradas" o "No se encontraron materias primas con [texto]" si el
 *                listado está vacío; null en los demás casos
 * @param materiasPrimas materias primas de la página pedida, ordenadas por Nombre; vacío si no hay ninguna
 * @param pagina número de la página actual, desde 1
 * @param totalPaginas total de páginas de 20 registros; 0 si no hay ninguna materia prima
 */
public record ConsultaMateriasPrimasDto(
        String mensaje, List<ExistenciaMateriaPrimaDto> materiasPrimas, int pagina, int totalPaginas) {
}