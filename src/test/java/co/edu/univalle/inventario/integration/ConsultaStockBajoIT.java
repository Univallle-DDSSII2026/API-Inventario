package co.edu.univalle.inventario.integration;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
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

import com.jayway.jsonpath.JsonPath;

/**
 * Prueba la consulta de artículos en stock bajo (HU_CUTIT_07) de punta a punta contra PostgreSQL.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("it")
class ConsultaStockBajoIT {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer(DockerImageName.parse("postgres:17.9-alpine"));

    static {
        POSTGRES.start();
    }

    private static final String RUTA = "/inventario/stock-bajo";

    @Value("${local.server.port}")
    private int puerto;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void limpiarDatos() {
        jdbc.update("DELETE FROM movimiento");
        jdbc.update("DELETE FROM articulo");
    }

    @Test
    void deberia_listar_solo_stock_bajo_excluir_iguales_y_ordenar_por_faltante_desc_y_nombre_asc() {
        insertar("MP-80001", "Zorro acero", "MATERIA_PRIMA", "kg", "2.50", "12.50");
        insertar("PT-80001", "Biela", "PRODUCTO_TERMINADO", null, "5", "10");
        insertar("AT-80001", "Anillo", "ARTICULO_TERCEROS", null, "0", "5");
        insertar("PT-80002", "Cadena igual", "PRODUCTO_TERMINADO", null, "5", "5");
        insertar("AT-80002", "Kit sobrado", "ARTICULO_TERCEROS", null, "8", "3");
        insertar("MP-80002", "Cero exacto", "MATERIA_PRIMA", "und", "0", "0");

        Respuesta respuesta = enviar(RUTA);

        assertThat(respuesta.estado()).isEqualTo(200);
        assertThat(texto(respuesta, "$.mensaje")).isNull();
        assertThat(entero(respuesta, "$.pagina")).isEqualTo(1);
        assertThat(entero(respuesta, "$.totalPaginas")).isEqualTo(1);
        assertThat(cantidad(respuesta)).isEqualTo(3);

        assertThat(texto(respuesta, "$.articulos[0].codigo")).isEqualTo("MP-80001");
        assertThat(texto(respuesta, "$.articulos[0].nombre")).isEqualTo("Zorro acero");
        assertThat(texto(respuesta, "$.articulos[0].tipo")).isEqualTo("Materia prima");
        assertThat(texto(respuesta, "$.articulos[0].unidadMedida")).isEqualTo("kg");
        assertThat(numero(respuesta, "$.articulos[0].existencias")).isEqualByComparingTo("2.50");
        assertThat(numero(respuesta, "$.articulos[0].umbralMinimo")).isEqualByComparingTo("12.50");
        assertThat(numero(respuesta, "$.articulos[0].faltante")).isEqualByComparingTo("10.00");

        assertThat(texto(respuesta, "$.articulos[1].codigo")).isEqualTo("AT-80001");
        assertThat(texto(respuesta, "$.articulos[1].tipo")).isEqualTo("Artículo de terceros");
        assertThat(texto(respuesta, "$.articulos[1].unidadMedida")).isNull();
        assertThat(numero(respuesta, "$.articulos[1].faltante")).isEqualByComparingTo("5");

        assertThat(texto(respuesta, "$.articulos[2].codigo")).isEqualTo("PT-80001");
        assertThat(texto(respuesta, "$.articulos[2].tipo")).isEqualTo("Producto terminado");
        assertThat(texto(respuesta, "$.articulos[2].unidadMedida")).isNull();
        assertThat(numero(respuesta, "$.articulos[2].faltante")).isEqualByComparingTo("5");
    }

    @Test
    void deberia_paginar_de_20_en_20_e_indicar_pagina_actual_y_total() {
        for (int i = 1; i <= 25; i++) {
            insertar("PT-81%03d".formatted(i), "Pieza %02d".formatted(i),
                    "PRODUCTO_TERMINADO", null, "0", String.valueOf(30 - i));
        }

        Respuesta primera = enviar(RUTA);
        Respuesta segunda = enviar(RUTA + "?pagina={p}", "2");
        Respuesta invalida = enviar(RUTA + "?pagina={p}", "abc");
        Respuesta fueraDeRango = enviar(RUTA + "?pagina={p}", "99");

        assertThat(cantidad(primera)).isEqualTo(20);
        assertThat(entero(primera, "$.pagina")).isEqualTo(1);
        assertThat(entero(primera, "$.totalPaginas")).isEqualTo(2);
        assertThat(texto(primera, "$.articulos[0].nombre")).isEqualTo("Pieza 01");

        assertThat(cantidad(segunda)).isEqualTo(5);
        assertThat(entero(segunda, "$.pagina")).isEqualTo(2);
        assertThat(entero(segunda, "$.totalPaginas")).isEqualTo(2);
        assertThat(texto(segunda, "$.articulos[0].nombre")).isEqualTo("Pieza 21");

        assertThat(entero(invalida, "$.pagina")).isEqualTo(1);
        assertThat(cantidad(invalida)).isEqualTo(20);

        assertThat(fueraDeRango.estado()).isEqualTo(200);
        assertThat(cantidad(fueraDeRango)).isZero();
        assertThat(entero(fueraDeRango, "$.totalPaginas")).isEqualTo(2);
    }

    @Test
    void deberia_filtrar_por_uno_o_varios_tipos_manteniendo_el_orden() {
        insertar("MP-82001", "Acero", "MATERIA_PRIMA", "kg", "1.00", "4.00");
        insertar("PT-82001", "Cadena", "PRODUCTO_TERMINADO", null, "1", "9");
        insertar("AT-82001", "Motosierra", "ARTICULO_TERCEROS", null, "0", "6");

        Respuesta soloMp = enviar(RUTA + "?tipo={t}", "Materia prima");
        Respuesta dosTipos = enviar(RUTA + "?tipo={t1}&tipo={t2}", "Materia prima", "Artículo de terceros");

        assertThat(soloMp.estado()).isEqualTo(200);
        assertThat(cantidad(soloMp)).isEqualTo(1);
        assertThat(texto(soloMp, "$.articulos[0].codigo")).isEqualTo("MP-82001");

        assertThat(dosTipos.estado()).isEqualTo(200);
        assertThat(cantidad(dosTipos)).isEqualTo(2);
        assertThat(texto(dosTipos, "$.articulos[0].codigo")).isEqualTo("AT-82001");
        assertThat(texto(dosTipos, "$.articulos[1].codigo")).isEqualTo("MP-82001");
    }

    @Test
    void deberia_responder_200_con_mensaje_cuando_no_hay_articulos_en_stock_bajo() {
        insertar("PT-83001", "Cadena normal", "PRODUCTO_TERMINADO", null, "10", "5");

        Respuesta sinFiltro = enviar(RUTA);

        assertThat(sinFiltro.estado()).isEqualTo(200);
        assertThat(texto(sinFiltro, "$.mensaje"))
                .isEqualTo("No hay artículos con existencias por debajo de su umbral mínimo");
        assertThat(cantidad(sinFiltro)).isZero();
        assertThat(entero(sinFiltro, "$.pagina")).isEqualTo(1);
        assertThat(entero(sinFiltro, "$.totalPaginas")).isZero();

        insertar("PT-83002", "Cadena baja", "PRODUCTO_TERMINADO", null, "1", "5");
        Respuesta filtroSinResultados = enviar(RUTA + "?tipo={t}", "Materia prima");

        assertThat(filtroSinResultados.estado()).isEqualTo(200);
        assertThat(texto(filtroSinResultados, "$.mensaje"))
                .isEqualTo("No hay artículos con existencias por debajo de su umbral mínimo");
        assertThat(cantidad(filtroSinResultados)).isZero();
    }

    @Test
    void deberia_rechazar_con_400_cuando_algun_tipo_no_es_valido() {
        Respuesta unicoInvalido = enviar(RUTA + "?tipo={t}", "Insumo");
        Respuesta mixtoInvalido = enviar(RUTA + "?tipo={t1}&tipo={t2}", "Materia prima", "Otro");

        assertThat(unicoInvalido.estado()).isEqualTo(400);
        assertThat(texto(unicoInvalido, "$.mensaje")).isEqualTo("El Tipo de artículo Insumo no es válido");

        assertThat(mixtoInvalido.estado()).isEqualTo(400);
        assertThat(texto(mixtoInvalido, "$.mensaje")).isEqualTo("El Tipo de artículo Otro no es válido");
    }

    private void insertar(String codigo, String nombre, String tipo, String unidadMedida,
            String existencias, String umbralMinimo) {
        jdbc.update("INSERT INTO articulo (codigo, nombre, tipo, unidad_medida, existencias, umbral_minimo) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                codigo, nombre, tipo, unidadMedida, new BigDecimal(existencias), new BigDecimal(umbralMinimo));
    }

    private Respuesta enviar(String plantilla, Object... variables) {
        return RestClient.create("http://localhost:" + puerto).get().uri(plantilla, variables)
                .exchange((solicitud, respuesta) -> new Respuesta(respuesta.getStatusCode().value(),
                        new String(respuesta.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    }

    private static int cantidad(Respuesta respuesta) {
        return entero(respuesta, "$.articulos.length()");
    }

    private static int entero(Respuesta respuesta, String ruta) {
        return JsonPath.read(respuesta.cuerpo(), ruta);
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
