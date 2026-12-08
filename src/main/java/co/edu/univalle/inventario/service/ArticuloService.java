package co.edu.univalle.inventario.service;

import co.edu.univalle.inventario.command.DefinirUmbralCommand;
import co.edu.univalle.inventario.command.ModificarArticuloCommand;
import co.edu.univalle.inventario.command.RegistrarArticuloTercerosCommand;
import co.edu.univalle.inventario.command.RegistrarMateriaPrimaCommand;
import co.edu.univalle.inventario.exception.ArticuloNoEncontradoException;
import co.edu.univalle.inventario.exception.NombreDuplicadoException;
import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.Consecutivo;
import co.edu.univalle.inventario.model.EstadoExistencias;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.notificaciones.NotificadorStock;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import co.edu.univalle.inventario.repository.ConsecutivoRepository;
import co.edu.univalle.inventario.validator.ArticuloValidator;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Casos de uso de artículos (Service de la Logic Layer; DAS v1.3, Figura 5).
 */
@Service
@RequiredArgsConstructor
public class ArticuloService {

    private final ArticuloRepository articuloRepository;
    private final ConsecutivoRepository consecutivoRepository;
    private final ArticuloValidator articuloValidator;
    private final NotificadorStock notificadorStock;

    /**
     * Consulta un artículo por su código.
     * @param codigo código del artículo (por ejemplo, AT-00001)
     * @return el artículo, o vacío si no existe
     */
    @Transactional(readOnly = true)
    public Optional<Articulo> consultarArticulo(String codigo) {
        return articuloRepository.findByCodigo(codigo);
    }

    /**
     * Registra un artículo de terceros (HU_CUTIT_14): valida que el nombre sea único, bloquea el consecutivo del
     * prefijo AT, genera el código y guarda el artículo con Existencias 0 y Umbral mínimo 0.
     * @param command nombre y descripción ya ajustados
     * @return el artículo guardado, con su código
     * @throws NombreDuplicadoException si ya existe un artículo con ese nombre
     */
    @Transactional
    public Articulo registrar(RegistrarArticuloTercerosCommand command) {
        return guardarNuevo(TipoArticulo.ARTICULO_TERCEROS, command);
    }

    /**
     * Registra un producto terminado (HU_CUTIT_01): mismas reglas que el artículo de terceros, con el consecutivo del
     * prefijo PT y Tipo "Producto terminado".
     * @param command nombre y descripción ya ajustados
     * @return el artículo guardado, con su código
     * @throws NombreDuplicadoException si ya existe un artículo con ese nombre
     */
    @Transactional
    public Articulo registrarProductoTerminado(RegistrarArticuloTercerosCommand command) {
        return guardarNuevo(TipoArticulo.PRODUCTO_TERMINADO, command);
    }

    /**
     * Registra una materia prima (HU_CUTIT_11): valida la Unidad de medida y luego aplica las mismas reglas que los
     * demás registros, con el consecutivo del prefijo MP y Tipo "Materia prima".
     * @param command nombre y descripción ya ajustados, y Unidad de medida recibida
     * @return el artículo guardado, con su código
     * @throws co.edu.univalle.inventario.exception.SolicitudInvalidaException si la Unidad de medida está vacía o
     *         no es válida
     * @throws NombreDuplicadoException si ya existe un artículo con ese nombre
     */
    @Transactional
    public Articulo registrarMateriaPrima(RegistrarMateriaPrimaCommand command) {
        articuloValidator.validarUnidadMedida(command.unidadMedida());
        return guardarNuevo(TipoArticulo.MATERIA_PRIMA, command.nombre(), command.descripcion(),
                command.unidadMedida());
    }

    /**
     * Define el Umbral mínimo de un artículo (HU_CUTIT_06): valida los campos obligatorios, el formato del código,
     * que el artículo exista y el valor del umbral según su tipo y unidad de medida; luego reemplaza el umbral. Si el
     * nuevo umbral saca al artículo de "Stock bajo", avisa la reposición a Notificaciones.
     * @param command código de la ruta y Umbral mínimo recibido
     * @return el artículo con el nuevo Umbral mínimo
     * @throws co.edu.univalle.inventario.exception.SolicitudInvalidaException si algún criterio 2 a 4 no se cumple
     * @throws ArticuloNoEncontradoException si no existe un artículo con ese código
     */
    @Transactional
    public Articulo definirUmbral(DefinirUmbralCommand command) {
        String codigo = command.codigo() == null ? null : command.codigo().strip();
        articuloValidator.validarObligatorios(codigo, command.umbralMinimo());
        articuloValidator.validarFormatoCodigo(codigo);
        Articulo articulo = articuloRepository.findBloqueadoByCodigo(codigo)
                .orElseThrow(() -> new ArticuloNoEncontradoException(codigo));
        EstadoExistencias estadoAntes = articulo.estadoExistencias();
        articulo.definirUmbral(articuloValidator.validarUmbral(articulo, command.umbralMinimo()));
        Articulo guardado = articuloRepository.saveAndFlush(articulo);
        // Si el nuevo umbral saca al artículo de "Stock bajo", se avisa la reposición.
        notificadorStock.notificarReposicion(guardado, estadoAntes);
        return guardado;
    }

    /**
     * Modifica el Nombre y la Descripción de un artículo (HU_CUTIT_10): valida el código, que el artículo exista y que
     * el nuevo nombre no lo use otro artículo; luego reemplaza los dos campos sin tocar Existencias ni movimientos. Si
     * la Descripción no se envía, se conserva la actual.
     * @param command código de la ruta y nuevos Nombre y Descripción, ya con los espacios ajustados
     * @return el artículo modificado
     * @throws co.edu.univalle.inventario.exception.SolicitudInvalidaException si el código está vacío o no tiene el
     *         formato XX-00000
     * @throws ArticuloNoEncontradoException si no existe un artículo con ese código
     * @throws NombreDuplicadoException si otro artículo ya tiene ese nombre
     */
    @Transactional
    public Articulo modificar(ModificarArticuloCommand command) {
        String codigo = command.codigo() == null ? null : command.codigo().strip();
        articuloValidator.validarCodigoObligatorio(codigo);
        articuloValidator.validarFormatoCodigo(codigo);
        // Se bloquea la fila: así las Existencias no cambian entre que se lee y se guarda el artículo.
        Articulo articulo = articuloRepository.findBloqueadoByCodigo(codigo)
                .orElseThrow(() -> new ArticuloNoEncontradoException(codigo));
        articuloValidator.validarNombreModificado(articulo, command.nombre());
        String descripcion = command.descripcion() == null
                ? articulo.getDescripcion()
                : descripcionOpcional(command.descripcion());
        articulo.modificarDatos(command.nombre(), descripcion);
        try {
            return articuloRepository.saveAndFlush(articulo);
        } catch (DataIntegrityViolationException excepcion) {
            // El índice único de nombre rechazó una modificación simultánea con el mismo nombre.
            throw new NombreDuplicadoException(command.nombre());
        }
    }

    private Articulo guardarNuevo(TipoArticulo tipo, RegistrarArticuloTercerosCommand command) {
        return guardarNuevo(tipo, command.nombre(), command.descripcion(), null);
    }

    private Articulo guardarNuevo(TipoArticulo tipo, String nombre, String descripcion, String unidadMedida) {
        articuloValidator.validarNombre(nombre);

        String prefijo = tipo.getPrefijo();
        Consecutivo consecutivo = consecutivoRepository.findByPrefijo(prefijo)
                .orElseThrow(() -> new IllegalStateException("No existe el consecutivo del prefijo " + prefijo));
        String codigo = consecutivo.siguiente();

        Articulo articulo = Articulo.nuevo(tipo, codigo, nombre, descripcionOpcional(descripcion), unidadMedida);
        try {
            return articuloRepository.saveAndFlush(articulo);
        } catch (DataIntegrityViolationException excepcion) {
            // El índice único de nombre rechazó un registro simultáneo con el mismo nombre.
            throw new NombreDuplicadoException(nombre);
        }
    }

    private static String descripcionOpcional(String descripcion) {
        return descripcion == null || descripcion.isBlank() ? null : descripcion;
    }
}