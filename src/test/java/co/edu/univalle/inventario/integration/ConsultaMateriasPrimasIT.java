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
 * Prueba el listado de materias primas (HU_CUTIT_08) de punta a punta: petición HTTP real contra PostgreSQL.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("it")
class ConsultaMateriasPrimasIT {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:17.9-alpine"));

    static {
        POSTGRES.start();
    }

    private static final String RUTA = "/inventario/materias-primas";
    private static final String SIN_MATERIAS = "No hay materias primas registradas";

    @Value("${local.server.port}")
    private int puerto;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void prepararDatos() {
        jdbc.update("DELETE FROM articulo WHERE tipo = 'MATERIA_PRIMA' OR codigo IN ('PT-95001', 'AT-95001')");
        insertarMateria("MP-95901", "Alambre de acero", "Para soldadura", "m", "2.5", "3");
        insertarMateria("MP-95902", "Tornillo und", null, "und", "7", "5");
        for (int i = 1; i <= 25; i++) {
            insertarMateria("MP-95%03d".formatted(i), "Zeta lista %02d".formatted(i), null, "kg", "1.5", "0");
        }
        jdbc.update("INSERT INTO articulo (codigo, nombre, tipo, existencias, umbral_minimo) VALUES "
                + "('PT-95001', 'Zeta lista producto', 'PRODUCTO_TERMINADO', 0, 0), "
                + "('AT-95001', 'Zeta lista tercero', 'ARTICULO_TERCEROS', 0, 0)");
    }

    @Test
    void deberia_listar_solo_materias_primas_ordenadas_por_nombre_y_en_paginas_de_20() {
        Respuesta primera = enviar(RUTA);
        Respuesta segunda = enviar(RUTA + "?pagina={p}", "2");

        assertThat(primera.estado()).isEqualTo(200);
        assertThat(texto(primera, "$.mensaje")).isNull();
        assertThat(cantidad(primera)).isEqualTo(20);
        assertThat(entero(primera, "$.pagina")).isEqualTo(1);
        assertThat(entero(primera, "$.totalPaginas")).isEqualTo(2);
        assertThat(texto(primera, "$.materiasPrimas[0].codigo")).isEqualTo("MP-95901");
        assertThat(texto(primera, "$.materiasPrimas[1].codigo")).isEqualTo("MP-95902");
        assertThat(texto(primera, "$.materiasPrimas[2].nombre")).isEqualTo("Zeta lista 01");
        assertThat(cantidad(segunda)).isEqualTo(7);
        assertThat(entero(segunda, "$.pagina")).isEqualTo(2);
        assertThat(texto(segunda, "$.materiasPrimas[0].nombre")).isEqualTo("Zeta lista 19");
    }

    @Test
    void deberia_mostrar_las_seis_columnas_con_las_existencias_a_2_decimales() {
        Respuesta alambre = enviar(RUTA + "?buscar={b}", "alambre");
        Respuesta tornillo = enviar(RUTA + "?buscar={b}", "tornillo");

        assertThat(texto(alambre, "$.materiasPrimas[0].codigo")).isEqualTo("MP-95901");
        assertThat(texto(alambre, "$.materiasPrimas[0].nombre")).isEqualTo("Alambre de acero");
        assertThat(texto(alambre, "$.materiasPrimas[0].descripcion")).isEqualTo("Para soldadura");
        assertThat(texto(alambre, "$.materiasPrimas[0].unidadMedida")).isEqualTo("m");
        assertThat(numero(alambre, "$.materiasPrimas[0].existencias")).isEqualByComparingTo("2.50");
        assertThat(texto(alambre, "$.materiasPrimas[0].estadoExistencias")).isEqualTo("Stock bajo");
        assertThat(alambre.cuerpo()).doesNotContain("umbralMinimo", "\"tipo\"");
        assertThat(texto(tornillo, "$.materiasPrimas[0].unidadMedida")).isEqualTo("und");
        assertThat(texto(tornillo, "$.materiasPrimas[0].descripcion")).isNull();
        assertThat(numero(tornillo, "$.materiasPrimas[0].existencias")).isEqualByComparingTo("7.00");
        assertThat(texto(tornillo, "$.materiasPrimas[0].estadoExistencias")).isEqualTo("Normal");
    }

    @Test
    void deberia_buscar_por_codigo_igual_o_nombre_contenido_sin_distinguir_mayusculas() {
        Respuesta porCodigo = enviar(RUTA + "?buscar={b}", "mp-95901");
        Respuesta porNombre = enviar(RUTA + "?buscar={b}", "ALAMBRE DE");
        Respuesta codigoParcial = enviar(RUTA + "?buscar={b}", "MP-9590");

        assertThat(cantidad(porCodigo)).isEqualTo(1);
        assertThat(texto(porCodigo, "$.materiasPrimas[0].codigo")).isEqualTo("MP-95901");
        assertThat(cantidad(porNombre)).isEqualTo(1);
        assertThat(texto(porNombre, "$.materiasPrimas[0].codigo")).isEqualTo("MP-95901");
        assertThat(cantidad(codigoParcial)).isZero();
        assertThat(texto(codigoParcial, "$.mensaje")).isEqualTo("No se encontraron materias primas con MP-9590");
    }

    @Test
    void deberia_excluir_los_articulos_de_otros_tipos_al_buscar() {
        Respuesta primera = enviar(RUTA + "?buscar={b}", "zeta lista");
        Respuesta segunda = enviar(RUTA + "?buscar={b}&pagina={p}", "zeta lista", "2");

        assertThat(cantidad(primera)).isEqualTo(20);
        assertThat(cantidad(segunda)).isEqualTo(5);
        assertThat(entero(primera, "$.totalPaginas")).isEqualTo(2);
        assertThat(primera.cuerpo()).doesNotContain("PT-95001", "AT-95001");
        assertThat(segunda.cuerpo()).doesNotContain("PT-95001", "AT-95001");
    }

    @Test
    void deberia_listar_todo_si_buscar_esta_vacio_o_solo_tiene_espacios() {
        Respuesta vacio = enviar(RUTA + "?buscar={b}", "");
        Respuesta espacios = enviar(RUTA + "?buscar={b}", "   ");

        assertThat(cantidad(vacio)).isEqualTo(20);
        assertThat(entero(vacio, "$.totalPaginas")).isEqualTo(2);
        assertThat(cantidad(espacios)).isEqualTo(20);
        assertThat(entero(espacios, "$.totalPaginas")).isEqualTo(2);
    }

    @Test
    void deberia_rechazar_mas_de_100_caracteres_y_caracteres_no_permitidos() {
        Respuesta largo = enviar(RUTA + "?buscar={b}", "a".repeat(101));
        Respuesta permitido = enviar(RUTA + "?buscar={b}", "a".repeat(100));
        Respuesta invalido = enviar(RUTA + "?buscar={b}", "Acero@");

        assertThat(largo.estado()).isEqualTo(400);
        assertThat(texto(largo, "$.mensaje")).isEqualTo("El criterio de búsqueda no puede superar 100 caracteres");
        assertThat(permitido.estado()).isEqualTo(200);
        assertThat(invalido.estado()).isEqualTo(400);
        assertThat(texto(invalido, "$.mensaje")).isEqualTo("El criterio de búsqueda contiene caracteres no permitidos");
    }

    @Test
    void deberia_usar_la_primera_pagina_si_no_es_valida_y_devolver_vacia_una_pagina_fuera_de_rango() {
        Respuesta invalida = enviar(RUTA + "?pagina={p}", "abc");
        Respuesta fueraDeRango = enviar(RUTA + "?pagina={p}", "99");

        assertThat(entero(invalida, "$.pagina")).isEqualTo(1);
        assertThat(cantidad(invalida)).isEqualTo(20);
        assertThat(fueraDeRango.estado()).isEqualTo(200);
        assertThat(cantidad(fueraDeRango)).isZero();
        assertThat(entero(fueraDeRango, "$.totalPaginas")).isEqualTo(2);
    }

    @Test
    void deberia_informar_que_no_hay_materias_primas_registradas() {
        jdbc.update("DELETE FROM articulo WHERE tipo = 'MATERIA_PRIMA'");

        Respuesta respuesta = enviar(RUTA);

        assertThat(respuesta.estado()).isEqualTo(200);
        assertThat(texto(respuesta, "$.mensaje")).isEqualTo(SIN_MATERIAS);
        assertThat(cantidad(respuesta)).isZero();
        assertThat(entero(respuesta, "$.pagina")).isEqualTo(1);
        assertThat(entero(respuesta, "$.totalPaginas")).isZero();
    }

    @Test
    void deberia_informar_que_ninguna_materia_prima_coincide_con_el_texto() {
        Respuesta respuesta = enviar(RUTA + "?buscar={b}", " inexistente xyz ");

        assertThat(respuesta.estado()).isEqualTo(200);
        assertThat(texto(respuesta, "$.mensaje")).isEqualTo("No se encontraron materias primas con inexistente xyz");
        assertThat(cantidad(respuesta)).isZero();
        assertThat(entero(respuesta, "$.totalPaginas")).isZero();
    }

    @Test
    void deberia_buscar_sin_distinguir_mayusculas_en_nombres_con_tilde() {
        insertarMateria("MP-95903", "Ácido sulfúrico", null, "L", "0", "0");

        Respuesta minuscula = enviar(RUTA + "?buscar={b}", "ácido");
        Respuesta mayuscula = enviar(RUTA + "?buscar={b}", "ÁCIDO");

        assertThat(texto(minuscula, "$.materiasPrimas[0].codigo")).isEqualTo("MP-95903");
        assertThat(texto(mayuscula, "$.materiasPrimas[0].codigo")).isEqualTo("MP-95903");
    }

    private void insertarMateria(String codigo, String nombre, String descripcion, String unidad,
            String existencias, String umbral) {
        jdbc.update("INSERT INTO articulo (codigo, nombre, descripcion, tipo, unidad_medida, existencias, "
                + "umbral_minimo) VALUES (?, ?, ?, 'MATERIA_PRIMA', ?, ?, ?)",
                codigo, nombre, descripcion, unidad, new BigDecimal(existencias), new BigDecimal(umbral));
    }

    private Respuesta enviar(String plantilla, Object... variables) {
        return RestClient.create("http://localhost:" + puerto).get().uri(plantilla, variables)
                .exchange((solicitud, respuesta) -> new Respuesta(respuesta.getStatusCode().value(),
                        new String(respuesta.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    }

    private static int cantidad(Respuesta respuesta) {
        return entero(respuesta, "$.materiasPrimas.length()");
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