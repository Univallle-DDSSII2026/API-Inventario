package co.edu.univalle.inventario.integration;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.inventario.model.TipoArticulo;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("it")
class ConsultaArticulosTercerosIT {

    private static final String RUTA = "/inventario/articulos-terceros";
    private static final TipoArticulo TERCEROS = TipoArticulo.ARTICULO_TERCEROS;
    private static final String SIN_TERCEROS = "No hay artículos de terceros registrados";
    private static final String SIN_COINCIDENCIAS = "No se encontraron artículos de terceros con ";
    private static final String ERROR_LONGITUD = "El criterio de búsqueda no puede superar 100 caracteres";
    private static final String ERROR_CARACTERES = "El criterio de búsqueda contiene caracteres no permitidos";

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:17.9-alpine"));

    static {
        POSTGRES.start();
    }

    private final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${local.server.port}")
    private int puerto;

    @BeforeEach
    void preparar() {
        jdbc.update("DELETE FROM movimiento WHERE articulo_id IN "
                + "(SELECT id FROM articulo WHERE codigo LIKE 'AT-96%')");
        jdbc.update("DELETE FROM articulo WHERE codigo LIKE 'AT-96%' OR codigo LIKE 'PT-96%' OR codigo = 'MP-96001'");
        insertar("MP-96001", "Piñón para fabricar", TipoArticulo.MATERIA_PRIMA, null, "3.5", 1);
        insertar("PT-96001", "Piñón fabricado", TipoArticulo.PRODUCTO_TERMINADO, null, "5", 1);
    }

    @Test
    void deberia_listar_solo_terceros_al_omitir_o_dejar_en_blanco_el_criterio() {
        insertar("AT-96001", "Piñón", TERCEROS, null, "20", 20);

        verificarPagina(get(RUTA), 1, 1, "AT-96001");
        verificarPagina(buscar(""), 1, 1, "AT-96001");
        verificarPagina(buscar("   "), 1, 1, "AT-96001");
    }

    @Test
    void deberia_ordenar_por_nombre_y_mostrar_solo_las_cinco_columnas() {
        insertar("AT-96001", "Zapata", TERCEROS, "Sobre el umbral", "19.00", 18);
        insertar("AT-96002", "buje", TERCEROS, null, "18.00", 18);
        insertar("AT-96003", "Aro", TERCEROS, "Bajo el umbral", "17.00", 18);

        var filas = verificarPagina(get(RUTA), 1, 1, "AT-96003", "AT-96002", "AT-96001").path("articulos");
        verificarFila(filas.get(0), "AT-96003", "Aro", "Bajo el umbral", 17, "Stock bajo");
        verificarFila(filas.get(1), "AT-96002", "buje", null, 18, "Normal");
        verificarFila(filas.get(2), "AT-96001", "Zapata", "Sobre el umbral", 19, "Normal");
    }

    @Test
    void deberia_conservar_una_pagina_para_exactamente_20_terceros() {
        List<String> codigos = insertarSerie(20, 1, "Cadena");

        verificarPagina(get(RUTA), 1, 1, codigos.toArray(String[]::new));
    }

    @Test
    void deberia_repartir_21_terceros_en_orden_y_conservar_una_pagina_fuera_de_rango() {
        List<String> codigos = insertarSerie(21, 1, "Cadena");

        verificarPagina(get(RUTA), 1, 2, codigos.subList(0, 20).toArray(String[]::new));
        verificarPagina(get(RUTA + "?pagina={p}", "2"), 2, 2, codigos.get(20));
        verificarPagina(get(RUTA + "?pagina={p}", "3"), 3, 2);
    }

    @Test
    void deberia_contar_solo_el_tipo_y_las_coincidencias_de_la_busqueda() {
        List<String> codigos = insertarSerie(21, 1, "Cadena");
        insertarSerie(20, 22, "Filtro");
        for (int i = 2; i <= 21; i++) {
            insertar("PT-96%03d".formatted(i), "Cadena fabricada %02d".formatted(i),
                    TipoArticulo.PRODUCTO_TERMINADO, null, "2", 0);
        }

        verificarPagina(buscar("Cadena"), 1, 2, codigos.subList(0, 20).toArray(String[]::new));
        verificarPagina(get(RUTA + "?criterio={c}&pagina={p}", "Cadena", "2"), 2, 2, codigos.get(20));
        verificarPagina(get(RUTA + "?criterio={c}&pagina={p}", "Cadena", "3"), 3, 2);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-2", "abc"})
    void deberia_normalizar_pagina_invalida_a_la_primera(String pagina) {
        insertar("AT-96001", "Cadena", TERCEROS, null, "1", 0);

        verificarPagina(get(RUTA + "?pagina={p}", pagina), 1, 1, "AT-96001");
    }

    @Test
    void deberia_buscar_por_codigo_exacto_y_excluir_codigos_de_otros_tipos() {
        insertar("AT-96001", "Cadena", TERCEROS, null, "6", 0);

        verificarPagina(buscar("AT-96001"), 1, 1, "AT-96001");
        verificarPagina(buscar("at-96001"), 1, 1, "AT-96001");
        verificarVacia(buscar("AT-9600"), SIN_COINCIDENCIAS + "AT-9600");
        verificarVacia(buscar("MP-96001"), SIN_COINCIDENCIAS + "MP-96001");
        verificarVacia(buscar("PT-96001"), SIN_COINCIDENCIAS + "PT-96001");
    }

    @Test
    void deberia_buscar_por_nombre_parcial_con_tildes_y_simbolos_solo_entre_terceros() {
        insertar("AT-96001", "Piñón Ácido #2 (3/4)", TERCEROS, null, "6", 0);
        insertar("AT-96002", "Kit Acido", TERCEROS, null, "2", 0);

        verificarPagina(buscar("  PiÑóN  "), 1, 1, "AT-96001");
        verificarPagina(buscar("ÁCIDO #2 (3/4)"), 1, 1, "AT-96001");
        verificarPagina(buscar("ácido"), 1, 1, "AT-96001");
        verificarPagina(buscar("acido"), 1, 1, "AT-96002");
    }

    @Test
    void deberia_aceptar_100_caracteres_y_rechazar_longitudes_mayores() {
        String cien = "a".repeat(100);
        verificarVacia(buscar(cien), SIN_COINCIDENCIAS + cien);
        verificarError(buscar(cien + "a"), ERROR_LONGITUD);
        verificarError(buscar(" ".repeat(101)), ERROR_LONGITUD);
        verificarError(buscar(cien + "%"), ERROR_LONGITUD);
    }

    @ParameterizedTest
    @ValueSource(strings = {"50%", "AT_96001", "\tPiñón", "Piñón\n"})
    void deberia_rechazar_caracteres_no_permitidos_por_http(String criterio) {
        verificarError(buscar(criterio), ERROR_CARACTERES);
    }

    @Test
    void deberia_informar_que_no_hay_terceros_en_el_listado_general() {
        verificarVacia(get(RUTA), SIN_TERCEROS);
        verificarVacia(buscar(""), SIN_TERCEROS);
        verificarVacia(buscar("   "), SIN_TERCEROS);
    }

    @Test
    void deberia_informar_que_la_busqueda_no_coincide_aunque_haya_otros_tipos() {
        verificarVacia(buscar("  Piñón  "), SIN_COINCIDENCIAS + "Piñón");

        insertar("AT-96001", "Cadena", TERCEROS, null, "6", 0);

        verificarVacia(buscar("  Piñón  "), SIN_COINCIDENCIAS + "Piñón");
    }

    @Test
    void deberia_reflejar_el_saldo_y_el_estado_despues_de_una_salida_hu05() {
        insertar("AT-96001", "Piñón", TERCEROS, null, "20", 20);
        var antes = verificarPagina(buscar("AT-96001"), 1, 1, "AT-96001").at("/articulos/0");
        verificarFila(antes, "AT-96001", "Piñón", null, 20, "Normal");

        String fecha = LocalDate.now(ZoneId.of("America/Bogota")).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        var salida = cliente().post().uri("/inventario/salidas/pedidos/articulos-terceros")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"referenciaPedido":"PED-HU09","fecha":"%s","lineas":[{"codigo":"AT-96001","cantidad":2}]}
                        """.formatted(fecha))
                .exchange((peticion, respuesta) -> new Respuesta(respuesta.getStatusCode().value(),
                        new String(respuesta.getBody().readAllBytes(), StandardCharsets.UTF_8)));

        assertThat(salida.estado()).isEqualTo(201);
        var cuerpo = json.readTree(salida.cuerpo());
        assertThat(cuerpo.path("mensaje").asString())
                .isEqualTo("Salida registrada: 1 línea(s) registrada(s) y 0 línea(s) rechazada(s)");
        assertThat(cuerpo.path("lineasRechazadas").isArray()).isTrue();
        assertThat(cuerpo.path("lineasRechazadas").size()).isZero();

        var despues = verificarPagina(buscar("AT-96001"), 1, 1, "AT-96001").at("/articulos/0");
        verificarFila(despues, "AT-96001", "Piñón", null, 18, "Stock bajo");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM movimiento m JOIN articulo a ON a.id = m.articulo_id "
                + "WHERE a.codigo = 'AT-96001'", Long.class)).isEqualTo(1L);
    }

    @Test
    void deberia_documentar_get_post_parametros_respuestas_y_seguridad_en_openapi() {
        var api = cuerpo(get("/v3/api-docs"), 200);
        var ruta = api.path("paths").path(RUTA);
        assertThat(ruta.path("post").isObject()).isTrue();
        var operacion = ruta.path("get");
        assertThat(operacion.isObject()).isTrue();

        var parametros = operacion.path("parameters");
        assertThat(parametros.size()).isEqualTo(2);
        verificarParametro(parametros, "criterio");
        verificarParametro(parametros, "pagina");
        for (JsonNode parametro : parametros) {
            if ("criterio".equals(parametro.path("name").asString())) {
                assertThat(parametro.at("/schema/maxLength").asInt()).isEqualTo(100);
            }
        }

        var respuestas = operacion.path("responses");
        var esquema = resolverEsquema(api, respuestas.path("200").at("/content/application~1json/schema"),
                "ConsultaArticulosTercerosDto");
        verificarPropiedades(esquema, "mensaje", "articulos", "pagina", "totalPaginas");
        var fila = resolverEsquema(api, esquema.at("/properties/articulos/items"), "ExistenciaArticuloTercerosDto");
        verificarPropiedades(fila, "codigo", "nombre", "descripcion", "existencias", "estadoExistencias");
        var error = resolverEsquema(api, respuestas.path("400").at("/content/application~1json/schema"),
                "ErrorResponse");
        verificarPropiedades(error, "codigo", "mensaje");

        assertThat(api.at("/security/0/ApiKey").isArray()).isTrue();
        var seguridad = operacion.has("security") ? operacion.path("security") : api.path("security");
        assertThat(seguridad.at("/0/ApiKey").isArray()).isTrue();
        var llave = api.at("/components/securitySchemes/ApiKey");
        assertThat(llave.path("type").asString()).isEqualTo("apiKey");
        assertThat(llave.path("in").asString()).isEqualTo("header");
        assertThat(llave.path("name").asString()).isEqualTo("X-API-Key");
        var existencias = fila.at("/properties/existencias");
        assertThat(existencias.path("type").asString())
                .as("Tipo de existencias en OpenAPI: %s", existencias).isEqualTo("integer");
    }

    private void insertar(String codigo, String nombre, TipoArticulo tipo, String descripcion,
            String saldo, int umbral) {
        jdbc.update("""
                INSERT INTO articulo (codigo, nombre, tipo, descripcion, existencias, umbral_minimo, unidad_medida)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, codigo, nombre, tipo.name(), descripcion, new BigDecimal(saldo), umbral,
                tipo == TipoArticulo.MATERIA_PRIMA ? "kg" : null);
    }

    private List<String> insertarSerie(int cantidad, int inicio, String nombre) {
        List<String> codigos = new ArrayList<>();
        for (int i = inicio; i < inicio + cantidad; i++) {
            String codigo = "AT-96%03d".formatted(i);
            insertar(codigo, "%s %02d".formatted(nombre, i), TERCEROS, null, "1", 0);
            codigos.add(codigo);
        }
        return codigos;
    }

    private RestClient cliente() {
        return RestClient.create("http://localhost:" + puerto);
    }

    private Respuesta buscar(String criterio) {
        return get(RUTA + "?criterio={c}", criterio);
    }

    private Respuesta get(String plantilla, Object... parametros) {
        return cliente().get().uri(plantilla, parametros)
                .exchange((peticion, respuesta) -> new Respuesta(respuesta.getStatusCode().value(),
                        new String(respuesta.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    }

    private JsonNode cuerpo(Respuesta respuesta, int estado) {
        assertThat(respuesta.estado()).as("Respuesta HTTP: %s", respuesta.cuerpo()).isEqualTo(estado);
        return json.readTree(respuesta.cuerpo());
    }

    private JsonNode verificarPagina(Respuesta respuesta, int pagina, int totalPaginas, String... codigos) {
        var datos = cuerpo(respuesta, 200);
        assertThat(datos.path("mensaje").isNull()).isTrue();
        assertThat(datos.path("pagina").asInt()).isEqualTo(pagina);
        assertThat(datos.path("totalPaginas").asInt()).isEqualTo(totalPaginas);
        var articulos = datos.path("articulos");
        assertThat(articulos.isArray()).isTrue();
        assertThat(articulos).extracting(fila -> fila.path("codigo").asString()).containsExactly(codigos);
        return datos;
    }

    private void verificarVacia(Respuesta respuesta, String mensaje) {
        var datos = cuerpo(respuesta, 200);
        assertThat(datos.path("mensaje").asString()).isEqualTo(mensaje);
        assertThat(datos.path("articulos").isArray()).isTrue();
        assertThat(datos.path("articulos").size()).isZero();
        assertThat(datos.path("pagina").asInt()).isEqualTo(1);
        assertThat(datos.path("totalPaginas").isIntegralNumber()).isTrue();
        assertThat(datos.path("totalPaginas").asInt()).isZero();
    }

    private void verificarError(Respuesta respuesta, String mensaje) {
        var datos = cuerpo(respuesta, 400);
        assertThat(datos.size()).isEqualTo(2);
        assertThat(datos.path("codigo").isIntegralNumber()).isTrue();
        assertThat(datos.path("codigo").asInt()).isEqualTo(400);
        assertThat(datos.path("mensaje").asString()).isEqualTo(mensaje);
    }

    private static void verificarFila(JsonNode fila, String codigo, String nombre, String descripcion,
            int existencias, String estado) {
        assertThat(fila.size()).isEqualTo(5);
        assertThat(fila.path("codigo").asString()).isEqualTo(codigo);
        assertThat(fila.path("nombre").asString()).isEqualTo(nombre);
        if (descripcion == null) {
            assertThat(fila.path("descripcion").isNull()).isTrue();
        } else {
            assertThat(fila.path("descripcion").asString()).isEqualTo(descripcion);
        }
        assertThat(fila.path("existencias").isIntegralNumber()).isTrue();
        assertThat(fila.path("existencias").asInt()).isEqualTo(existencias);
        assertThat(fila.path("estadoExistencias").asString()).isEqualTo(estado);
    }

    private static void verificarParametro(JsonNode parametros, String nombre) {
        List<JsonNode> coincidencias = new ArrayList<>();
        for (JsonNode parametro : parametros) {
            if (nombre.equals(parametro.path("name").asString())) {
                coincidencias.add(parametro);
            }
        }
        assertThat(coincidencias).singleElement().satisfies(parametro -> {
            assertThat(parametro.path("in").asString()).isEqualTo("query");
            assertThat(parametro.path("required").asBoolean()).isFalse();
            assertThat(parametro.at("/schema/type").asString()).isEqualTo("string");
        });
    }

    private static JsonNode resolverEsquema(JsonNode api, JsonNode referencia, String nombre) {
        String destino = referencia.path("$ref").asString();
        assertThat(destino).isEqualTo("#/components/schemas/" + nombre);
        return api.at(destino.substring(1));
    }

    private static void verificarPropiedades(JsonNode esquema, String... nombres) {
        var propiedades = esquema.path("properties");
        assertThat(propiedades.size()).isEqualTo(nombres.length);
        for (String nombre : nombres) {
            assertThat(propiedades.has(nombre)).as("Propiedad %s", nombre).isTrue();
        }
    }

    private record Respuesta(int estado, String cuerpo) {
    }
}
