package co.edu.univalle.inventario.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * Prueba la consulta de existencias (HU_CUTIT_02) de punta a punta: petición HTTP real contra PostgreSQL.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("it")
class ConsultaExistenciasIT {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:17.9-alpine"));

    static {
        POSTGRES.start();
    }

    private static final String RUTA = "/inventario/existencias";

    @Value("${local.server.port}")
    private int puerto;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void prepararDatos() {
        // Limpia datos propios del IT y los de la paginación.
        jdbc.update("DELETE FROM articulo WHERE nombre LIKE 'Zeta paginacion%' "
                + "OR codigo IN ('MP-91001', 'PT-77001', 'MP-91002', 'PT-77002')");

        // Paginación: 25 artículos con nombre propio.
        for (int i = 1; i <= 25; i++) {
            jdbc.update("INSERT INTO articulo (codigo, nombre, tipo, existencias, umbral_minimo) "
                            + "VALUES (?, ?, 'PRODUCTO_TERMINADO', 0, 0)",
                    "PT-91%03d".formatted(i), "Zeta paginacion %02d".formatted(i));
        }

        // Tildes.
        jdbc.update("INSERT INTO articulo (codigo, nombre, tipo, unidad_medida, existencias, umbral_minimo) "
                + "VALUES ('MP-91001', 'Ácido sulfúrico', 'MATERIA_PRIMA', 'L', 2.5, 1)");

        // Código igual al nombre (duplicado lógico).
        jdbc.update("INSERT INTO articulo (codigo, nombre, tipo, existencias, umbral_minimo) "
                + "VALUES ('PT-77001', 'PT-77001', 'PRODUCTO_TERMINADO', 0, 0)");

        // Aislamiento: datos propios para el test de columnas y formato.
        jdbc.update("INSERT INTO articulo (codigo, nombre, tipo, unidad_medida, existencias, umbral_minimo) "
                + "VALUES ('MP-91002', 'Acero propio', 'MATERIA_PRIMA', 'kg', 50.00, 10.00)");
        jdbc.update("INSERT INTO articulo (codigo, nombre, tipo, existencias, umbral_minimo) "
                + "VALUES ('PT-77002', 'Cadena propia', 'PRODUCTO_TERMINADO', 10, 5)");
    }

    @Test
    void deberia_pedir_el_criterio_si_falta_o_esta_vacio() {
        verificarRechazo(enviar(RUTA), "Ingrese el nombre o el código del artículo");
        verificarRechazo(enviar(RUTA + "?criterio={c}", ""), "Ingrese el nombre o el código del artículo");
        verificarRechazo(enviar(RUTA + "?criterio={c}", "   "), "Ingrese el nombre o el código del artículo");
    }

    @Test
    void deberia_rechazar_un_criterio_de_mas_de_100_caracteres() {
        verificarRechazo(enviar(RUTA + "?criterio={c}", "a".repeat(101)),
                "El criterio de búsqueda no puede superar 100 caracteres");
        assertThat(enviar(RUTA + "?criterio={c}", "a".repeat(100)).estado()).isEqualTo(200);
    }

    @Test
    void deberia_rechazar_caracteres_no_permitidos() {
        verificarRechazo(enviar(RUTA + "?criterio={c}", "Acero@"),
                "El criterio de búsqueda contiene caracteres no permitidos");
    }

    @Test
    void deberia_buscar_por_nombre_sin_distinguir_mayusculas_y_ordenar_por_nombre() {
        Respuesta respuesta = enviar(RUTA + "?criterio={c}", "RIPIT 5000");

        assertThat(respuesta.estado()).isEqualTo(200);
        assertThat(cantidad(respuesta)).isEqualTo(2);
        assertThat(texto(respuesta, "$.articulos[0].codigo")).isEqualTo("PT-00001");
        assertThat(texto(respuesta, "$.articulos[1].codigo")).isEqualTo("PT-00002");
        assertThat(entero(respuesta, "$.pagina")).isEqualTo(1);
        assertThat(entero(respuesta, "$.totalPaginas")).isEqualTo(1);
    }

    @Test
    void deberia_buscar_un_codigo_solo_si_es_igual_y_sin_distinguir_mayusculas() {
        Respuesta exacto = enviar(RUTA + "?criterio={c}", "pt-00001");
        Respuesta parcial = enviar(RUTA + "?criterio={c}", "PT-0000");

        assertThat(cantidad(exacto)).isEqualTo(1);
        assertThat(texto(exacto, "$.articulos[0].codigo")).isEqualTo("PT-00001");
        assertThat(cantidad(parcial)).isZero();
    }

    @Test
    void deberia_mostrar_una_sola_vez_el_articulo_cuyo_codigo_y_nombre_coinciden() {
        Respuesta respuesta = enviar(RUTA + "?criterio={c}", "pt-77001");

        assertThat(cantidad(respuesta)).isEqualTo(1);
        assertThat(texto(respuesta, "$.articulos[0].codigo")).isEqualTo("PT-77001");
    }

    @Test
    void deberia_responder_200_con_mensaje_si_nada_coincide() {
        Respuesta respuesta = enviar(RUTA + "?criterio={c}", "inexistente xyz");

        assertThat(respuesta.estado()).isEqualTo(200);
        assertThat(texto(respuesta, "$.mensaje"))
                .isEqualTo("No se encontraron artículos con el nombre o código inexistente xyz");
        assertThat(cantidad(respuesta)).isZero();
        assertThat(entero(respuesta, "$.pagina")).isEqualTo(1);
        assertThat(entero(respuesta, "$.totalPaginas")).isZero();
    }

    @Test
    void deberia_mostrar_todas_las_columnas_con_el_formato_de_cada_tipo() {
        Respuesta materia = enviar(RUTA + "?criterio={c}", "acero propio");
        Respuesta producto = enviar(RUTA + "?criterio={c}", "cadena propia");

        assertThat(texto(materia, "$.articulos[0].codigo")).isEqualTo("MP-91002");
        assertThat(texto(materia, "$.articulos[0].tipo")).isEqualTo("Materia prima");
        assertThat(texto(materia, "$.articulos[0].unidadMedida")).isEqualTo("kg");
        assertThat(numero(materia, "$.articulos[0].existencias")).isEqualByComparingTo("50.00");
        assertThat(numero(materia, "$.articulos[0].umbralMinimo")).isEqualByComparingTo("10.00");
        assertThat(texto(materia, "$.articulos[0].estadoExistencias")).isEqualTo("Normal");

        assertThat(texto(producto, "$.articulos[0].tipo")).isEqualTo("Producto terminado");
        assertThat(texto(producto, "$.articulos[0].unidadMedida")).isNull();
        assertThat(numero(producto, "$.articulos[0].existencias")).isEqualByComparingTo("10");
        assertThat(numero(producto, "$.articulos[0].umbralMinimo")).isEqualByComparingTo("5");
        assertThat(texto(producto, "$.articulos[0].estadoExistencias")).isEqualTo("Normal");
    }

    @Test
    void deberia_paginar_de_20_en_20_e_indicar_pagina_actual_y_total() {
        Respuesta primera = enviar(RUTA + "?criterio={c}", "zeta paginacion");
        Respuesta segunda = enviar(RUTA + "?criterio={c}&pagina={p}", "zeta paginacion", "2");

        assertThat(cantidad(primera)).isEqualTo(20);
        assertThat(entero(primera, "$.pagina")).isEqualTo(1);
        assertThat(entero(primera, "$.totalPaginas")).isEqualTo(2);
        assertThat(texto(primera, "$.articulos[0].nombre")).isEqualTo("Zeta paginacion 01");
        assertThat(cantidad(segunda)).isEqualTo(5);
        assertThat(entero(segunda, "$.pagina")).isEqualTo(2);
        assertThat(texto(segunda, "$.articulos[0].nombre")).isEqualTo("Zeta paginacion 21");
    }

    @Test
    void deberia_usar_la_primera_pagina_si_no_es_valida_y_devolver_vacia_una_pagina_fuera_de_rango() {
        Respuesta invalida = enviar(RUTA + "?criterio={c}&pagina={p}", "zeta paginacion", "abc");
        Respuesta fueraDeRango = enviar(RUTA + "?criterio={c}&pagina={p}", "zeta paginacion", "99");
        Respuesta enorme = enviar(RUTA + "?criterio={c}&pagina={p}", "zeta paginacion", "99999999999");

        assertThat(entero(invalida, "$.pagina")).isEqualTo(1);
        assertThat(cantidad(invalida)).isEqualTo(20);
        assertThat(fueraDeRango.estado()).isEqualTo(200);
        assertThat(cantidad(fueraDeRango)).isZero();
        assertThat(entero(fueraDeRango, "$.totalPaginas")).isEqualTo(2);
        assertThat(enorme.estado()).isEqualTo(200);
        assertThat(cantidad(enorme)).isZero();
    }

    @Test
    void deberia_buscar_sin_distinguir_mayusculas_en_nombres_con_tilde() {
        Respuesta minuscula = enviar(RUTA + "?criterio={c}", "ácido");
        Respuesta mayuscula = enviar(RUTA + "?criterio={c}", "ÁCIDO");

        assertThat(texto(minuscula, "$.articulos[0].codigo")).isEqualTo("MP-91001");
        assertThat(texto(mayuscula, "$.articulos[0].codigo")).isEqualTo("MP-91001");
    }

    private Respuesta enviar(String plantilla, Object... variables) {
        return RestClient.create("http://localhost:" + puerto).get().uri(plantilla, variables)
                .exchange((solicitud, respuesta) -> new Respuesta(respuesta.getStatusCode().value(),
                        new String(respuesta.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    }

    private static void verificarRechazo(Respuesta respuesta, String mensaje) {
        assertThat(respuesta.estado()).isEqualTo(400);
        assertThat(texto(respuesta, "$.mensaje")).isEqualTo(mensaje);
    }

    private static int cantidad(Respuesta respuesta) {
        return entero(respuesta, "$.articulos.length()");
    }

    private static int entero(Respuesta respuesta, String ruta) {
        Integer valor = JsonPath.read(respuesta.cuerpo(), ruta);
        return valor;
    }

    private static String texto(Respuesta respuesta, String ruta) {
        return JsonPath.read(respuesta.cuerpo(), ruta);
    }

    private static BigDecimal numero(Respuesta respuesta, String ruta) {
        Object valor = JsonPath.read(respuesta.cuerpo(), ruta);
        return new BigDecimal(String.valueOf(valor));
    }

    private record Respuesta(int estado, String cuerpo) {
    }
}