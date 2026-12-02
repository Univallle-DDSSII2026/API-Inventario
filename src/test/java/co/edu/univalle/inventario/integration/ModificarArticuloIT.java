package co.edu.univalle.inventario.integration;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.inventario.model.Articulo;
import co.edu.univalle.inventario.model.TipoArticulo;
import co.edu.univalle.inventario.repository.ArticuloRepository;
import co.edu.univalle.inventario.repository.MovimientoRepository;
import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * HU_CUTIT_10 de punta a punta contra un PostgreSQL real (Testcontainers), un caso por criterio de aceptación:
 * HTTP → Controller → DTO → Service → Validator → Repository → PostgreSQL → respuesta. Cada prueba crea sus propios
 * artículos (PT-0007x, MP-0007x y AT-0007x) para no depender del orden de ejecución.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("it")
class ModificarArticuloIT {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:17.9-alpine"));

    static {
        POSTGRES.start();
    }

    @Value("${local.server.port}")
    private int puerto;

    @Autowired
    private ArticuloRepository articuloRepository;

    @Autowired
    private MovimientoRepository movimientoRepository;

    private record Respuesta(int estado, String cuerpo) {
    }

    private Respuesta modificar(String codigo, String cuerpoJson) {
        // HttpURLConnection no admite PATCH: se usa el cliente HTTP del JDK, en HTTP/1.1.
        HttpClient cliente = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
        return RestClient.builder()
                .requestFactory(new JdkClientHttpRequestFactory(cliente))
                .baseUrl("http://localhost:" + puerto)
                .build()
                .patch()
                .uri("/inventario/articulos/{codigo}", codigo)
                .contentType(MediaType.APPLICATION_JSON)
                .body(cuerpoJson)
                .exchange((peticion, respuesta) -> new Respuesta(respuesta.getStatusCode().value(),
                        new String(respuesta.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    }

    private Articulo crear(TipoArticulo tipo, String codigo, String nombre, String descripcion, String unidad) {
        return articuloRepository.saveAndFlush(Articulo.nuevo(tipo, codigo, nombre, descripcion, unidad));
    }

    private Articulo recargar(String codigo) {
        return articuloRepository.findByCodigo(codigo).orElseThrow();
    }

    @Test
    void deberia_responder_200_con_el_mensaje_del_criterio_10_y_reemplazar_nombre_y_descripcion() {
        // Arrange
        crear(TipoArticulo.PRODUCTO_TERMINADO, "PT-00071", "Cadena IT vieja", "Descripción vieja", null);

        // Act
        Respuesta respuesta = modificar("PT-00071",
                "{\"nombre\":\"Cadena IT nueva\",\"descripcion\":\"Descripción nueva\"}");

        // Assert
        assertThat(respuesta.estado()).isEqualTo(200);
        assertThat(respuesta.cuerpo()).contains("Se modificó el artículo PT-00071 – Cadena IT nueva");
        assertThat(recargar("PT-00071").getNombre()).isEqualTo("Cadena IT nueva");
        assertThat(recargar("PT-00071").getDescripcion()).isEqualTo("Descripción nueva");
    }

    @Test
    void deberia_conservar_existencias_umbral_unidad_y_movimientos_al_modificar() {
        // Arrange
        Articulo materiaPrima = Articulo.nuevo(TipoArticulo.MATERIA_PRIMA, "MP-00071", "Acero IT", null, "kg");
        materiaPrima.incrementarExistencias(new BigDecimal("12.5"));
        materiaPrima.definirUmbral(new BigDecimal("4"));
        articuloRepository.saveAndFlush(materiaPrima);
        long movimientosAntes = movimientoRepository.count();

        // Act
        Respuesta respuesta = modificar("MP-00071", "{\"nombre\":\"Acero IT inoxidable\"}");

        // Assert
        assertThat(respuesta.estado()).isEqualTo(200);
        Articulo guardado = recargar("MP-00071");
        assertThat(guardado.getExistencias()).isEqualByComparingTo("12.5");
        assertThat(guardado.getUmbralMinimo()).isEqualByComparingTo("4");
        assertThat(guardado.getUnidadMedida()).isEqualTo("kg");
        assertThat(guardado.getTipo()).isEqualTo(TipoArticulo.MATERIA_PRIMA);
        assertThat(movimientoRepository.count()).isEqualTo(movimientosAntes);
    }

    @Test
    void deberia_modificar_articulos_de_los_tres_tipos() {
        // Arrange
        crear(TipoArticulo.PRODUCTO_TERMINADO, "PT-00072", "Producto IT tres tipos", null, null);
        crear(TipoArticulo.MATERIA_PRIMA, "MP-00072", "Materia IT tres tipos", null, "g");
        crear(TipoArticulo.ARTICULO_TERCEROS, "AT-00072", "Tercero IT tres tipos", null, null);

        // Act & Assert
        assertThat(modificar("PT-00072", "{\"nombre\":\"Producto IT modificado\"}").estado()).isEqualTo(200);
        assertThat(modificar("MP-00072", "{\"nombre\":\"Materia IT modificada\"}").estado()).isEqualTo(200);
        assertThat(modificar("AT-00072", "{\"nombre\":\"Tercero IT modificado\"}").estado()).isEqualTo(200);
    }

    @Test
    void deberia_conservar_la_descripcion_si_no_se_envia_y_borrarla_si_se_envia_vacia() {
        // Arrange
        crear(TipoArticulo.PRODUCTO_TERMINADO, "PT-00073", "Producto IT descripción", "Descripción original", null);

        // Act & Assert
        assertThat(modificar("PT-00073", "{\"nombre\":\"Producto IT descripción 2\"}").estado()).isEqualTo(200);
        assertThat(recargar("PT-00073").getDescripcion()).isEqualTo("Descripción original");

        assertThat(modificar("PT-00073", "{\"nombre\":\"Producto IT descripción 3\",\"descripcion\":\"\"}").estado())
                .isEqualTo(200);
        assertThat(recargar("PT-00073").getDescripcion()).isNull();
    }

    @Test
    void deberia_ajustar_los_espacios_del_nombre_y_aceptar_el_codigo_con_espacios() {
        // Arrange
        crear(TipoArticulo.PRODUCTO_TERMINADO, "PT-00074", "Producto IT espacios", null, null);

        // Act
        Respuesta respuesta = modificar(" PT-00074 ", "{\"nombre\":\"  Producto   IT   ajustado  \"}");

        // Assert
        assertThat(respuesta.estado()).isEqualTo(200);
        assertThat(respuesta.cuerpo()).contains("Se modificó el artículo PT-00074 – Producto IT ajustado");
        assertThat(recargar("PT-00074").getNombre()).isEqualTo("Producto IT ajustado");
    }

    @Test
    void deberia_responder_400_si_el_codigo_esta_vacio() {
        Respuesta respuesta = modificar(" ", "{\"nombre\":\"Nombre válido\"}");

        assertThat(respuesta.estado()).isEqualTo(400);
        assertThat(respuesta.cuerpo()).contains("El campo Código del artículo es obligatorio");
    }

    @Test
    void deberia_responder_400_si_el_codigo_no_tiene_el_formato() {
        Respuesta respuesta = modificar("PT-1", "{\"nombre\":\"Nombre válido\"}");

        assertThat(respuesta.estado()).isEqualTo(400);
        assertThat(respuesta.cuerpo()).contains("El Código del artículo no tiene el formato XX-00000");
    }

    @Test
    void deberia_responder_404_si_no_existe_un_articulo_con_ese_codigo() {
        Respuesta respuesta = modificar("PT-99999", "{\"nombre\":\"Nombre válido\"}");

        assertThat(respuesta.estado()).isEqualTo(404);
        assertThat(respuesta.cuerpo()).contains("No existe un artículo con el código PT-99999");
    }

    @Test
    void deberia_responder_400_si_el_nombre_esta_vacio_o_no_viene() {
        crear(TipoArticulo.PRODUCTO_TERMINADO, "PT-00075", "Producto IT obligatorio", null, null);

        assertThat(modificar("PT-00075", "{}").cuerpo()).contains("El campo Nombre es obligatorio");
        assertThat(modificar("PT-00075", "{\"nombre\":null}").cuerpo()).contains("El campo Nombre es obligatorio");
        Respuesta soloEspacios = modificar("PT-00075", "{\"nombre\":\"    \"}");

        assertThat(soloEspacios.estado()).isEqualTo(400);
        assertThat(soloEspacios.cuerpo()).contains("El campo Nombre es obligatorio");
        assertThat(recargar("PT-00075").getNombre()).isEqualTo("Producto IT obligatorio");
    }

    @Test
    void deberia_responder_400_si_el_nombre_tiene_menos_de_3_o_mas_de_100_caracteres() {
        crear(TipoArticulo.PRODUCTO_TERMINADO, "PT-00076", "Producto IT longitud", null, null);

        Respuesta corto = modificar("PT-00076", "{\"nombre\":\"ab\"}");
        Respuesta largo = modificar("PT-00076", "{\"nombre\":\"" + "a".repeat(101) + "\"}");

        assertThat(corto.estado()).isEqualTo(400);
        assertThat(corto.cuerpo()).contains("El Nombre debe tener entre 3 y 100 caracteres");
        assertThat(largo.estado()).isEqualTo(400);
        assertThat(largo.cuerpo()).contains("El Nombre debe tener entre 3 y 100 caracteres");
    }

    @Test
    void deberia_responder_400_si_el_nombre_tiene_caracteres_no_permitidos() {
        crear(TipoArticulo.PRODUCTO_TERMINADO, "PT-00077", "Producto IT caracteres", null, null);

        Respuesta respuesta = modificar("PT-00077", "{\"nombre\":\"Producto @ nuevo\"}");

        assertThat(respuesta.estado()).isEqualTo(400);
        assertThat(respuesta.cuerpo()).contains("El Nombre contiene caracteres no permitidos");
        assertThat(recargar("PT-00077").getNombre()).isEqualTo("Producto IT caracteres");
    }

    @Test
    void deberia_responder_400_si_la_descripcion_supera_500_caracteres_o_tiene_caracteres_no_permitidos() {
        crear(TipoArticulo.PRODUCTO_TERMINADO, "PT-00078", "Producto IT descripción larga", null, null);

        Respuesta larga = modificar("PT-00078", "{\"nombre\":\"Nombre válido\",\"descripcion\":\""
                + "a".repeat(501) + "\"}");
        Respuesta invalida = modificar("PT-00078", "{\"nombre\":\"Nombre válido\",\"descripcion\":\"Con * extra\"}");

        assertThat(larga.estado()).isEqualTo(400);
        assertThat(larga.cuerpo()).contains("La Descripción no puede superar 500 caracteres");
        assertThat(invalida.estado()).isEqualTo(400);
        assertThat(invalida.cuerpo()).contains("La Descripción contiene caracteres no permitidos");
    }

    @Test
    void deberia_responder_409_si_otro_articulo_de_cualquier_tipo_ya_tiene_el_nombre() {
        // Arrange
        crear(TipoArticulo.PRODUCTO_TERMINADO, "PT-00079", "Producto IT a modificar", null, null);
        crear(TipoArticulo.MATERIA_PRIMA, "MP-00079", "Nombre IT ocupado", null, "kg");

        // Act: mismo nombre con otras mayúsculas y espacios de más
        Respuesta respuesta = modificar("PT-00079", "{\"nombre\":\"  nombre   it OCUPADO \"}");

        // Assert
        assertThat(respuesta.estado()).isEqualTo(409);
        assertThat(respuesta.cuerpo()).contains("Ya existe un artículo con el nombre nombre it OCUPADO");
        assertThat(recargar("PT-00079").getNombre()).isEqualTo("Producto IT a modificar");
    }

    @Test
    void deberia_permitir_conservar_el_propio_nombre_o_cambiar_solo_las_mayusculas() {
        // Arrange
        crear(TipoArticulo.PRODUCTO_TERMINADO, "PT-00080", "Producto IT propio", "Descripción previa", null);

        // Act
        Respuesta mismoNombre = modificar("PT-00080", "{\"nombre\":\"Producto IT propio\",\"descripcion\":\"Nueva\"}");
        Respuesta otrasMayusculas = modificar("PT-00080", "{\"nombre\":\"PRODUCTO IT PROPIO\"}");

        // Assert
        assertThat(mismoNombre.estado()).isEqualTo(200);
        assertThat(otrasMayusculas.estado()).isEqualTo(200);
        assertThat(recargar("PT-00080").getNombre()).isEqualTo("PRODUCTO IT PROPIO");
        assertThat(recargar("PT-00080").getDescripcion()).isEqualTo("Nueva");
    }

    @Test
    void deberia_responder_400_si_el_cuerpo_no_es_un_json_legible() {
        crear(TipoArticulo.PRODUCTO_TERMINADO, "PT-00081", "Producto IT cuerpo", null, null);

        Respuesta respuesta = modificar("PT-00081", "esto no es json");

        assertThat(respuesta.estado()).isEqualTo(400);
        assertThat(respuesta.cuerpo()).contains("El cuerpo de la solicitud no es válido");
    }
}
