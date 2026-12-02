package co.edu.univalle.inventario.integration;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.inventario.dto.ErrorResponse;
import co.edu.univalle.inventario.dto.SalidaPedidoRechazadaDto;
import co.edu.univalle.inventario.dto.SalidaPedidoRegistradaDto;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("it")
class SalidaPedidoArticulosTercerosIT {

    private static final String RUTA = "/inventario/salidas/pedidos/articulos-terceros";
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgres:17.9-alpine"));

    static {
        POSTGRES.start();
    }

    private final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${local.server.port}")
    private int puerto;

    private LocalDate hoy;

    @BeforeEach
    void preparar() {
        jdbc.update("DELETE FROM movimiento");
        jdbc.update("""
                INSERT INTO articulo (codigo, nombre, tipo, existencias, umbral_minimo)
                VALUES ('AT-95001', 'Cadena HU05 A', 'ARTICULO_TERCEROS', 10, 2)
                ON CONFLICT (codigo) DO UPDATE SET existencias = 10
                """);
        jdbc.update("""
                INSERT INTO articulo (codigo, nombre, tipo, existencias, umbral_minimo)
                VALUES ('AT-95002', 'Cuchilla HU05 B', 'ARTICULO_TERCEROS', 6, 1)
                ON CONFLICT (codigo) DO UPDATE SET existencias = 6
                """);
        jdbc.update("""
                INSERT INTO articulo (codigo, nombre, tipo, existencias, umbral_minimo)
                VALUES ('PT-95001', 'Motosierra HU05', 'PRODUCTO_TERMINADO', 8, 1)
                ON CONFLICT (codigo) DO UPDATE SET existencias = 8
                """);
        hoy = LocalDate.now(ZoneId.of("America/Bogota"));
    }

    @Test
    void deberia_procesar_el_arreglo_final_y_persistir_movimientos_del_mismo_pedido() {
        var lineas = new ArrayList<>(List.of(linea("AT-95001", "1.0"), linea("PT-95001", 1),
                linea("AT-95002", 6)));
        lineas.remove(1);
        String referencia = " " + "P".repeat(28) + " ";
        var respuesta = enviar(cuerpoConLineas(referencia, hoy.format(FORMATO_FECHA), new ArrayList<>(lineas)));

        assertThat(respuesta.estado()).isEqualTo(201);
        var body = json.readValue(respuesta.cuerpo(), SalidaPedidoRegistradaDto.class);
        assertThat(body.mensaje()).isEqualTo("Salida registrada: 2 línea(s) registrada(s) y 0 línea(s) rechazada(s)");
        assertThat(body.lineasRechazadas()).isEmpty();

        var movimientos = jdbc.queryForList("""
                SELECT a.codigo, m.tipo, m.origen, m.cantidad, m.fecha, m.referencia, m.solicitud_id, m.fecha_registro
                FROM movimiento m JOIN articulo a ON a.id = m.articulo_id ORDER BY m.id
                """);
        assertThat(movimientos).hasSize(2);
        assertThat(movimientos).extracting(m -> m.get("codigo")).containsExactly("AT-95001", "AT-95002");
        assertThat(movimientos).allSatisfy(m -> {
            assertThat(m.get("tipo")).isEqualTo("Salida");
            assertThat(m.get("origen")).isEqualTo("Pedido");
            assertThat(((Date) m.get("fecha")).toLocalDate()).isEqualTo(hoy);
            assertThat(m.get("referencia")).isEqualTo(referencia);
            assertThat(m.get("solicitud_id")).isNotNull().isEqualTo(movimientos.get(0).get("solicitud_id"));
            assertThat(m.get("fecha_registro")).isNotNull();
        });
        assertThat((BigDecimal) movimientos.get(0).get("cantidad")).isEqualByComparingTo("1");
        assertThat((BigDecimal) movimientos.get(1).get("cantidad")).isEqualByComparingTo("6");
        assertThat(existenciasDe("AT-95001")).isEqualByComparingTo("9");
        assertThat(existenciasDe("AT-95002")).isEqualByComparingTo("0");
        assertThat(existenciasDe("PT-95001")).isEqualByComparingTo("8");
    }

    @Test
    void deberia_procesar_exito_parcial_y_reportar_errores_en_orden() {
        List<Object> lineas = new ArrayList<>();
        lineas.add(linea("AT-95001", 3));
        lineas.add(null);
        lineas.add(Map.of("cantidad", 2));
        lineas.add(linea("", 2));
        lineas.add(Map.of("codigo", "AT-95002"));
        lineas.add(linea("AT-12", 1));
        lineas.add(linea("AT-99999", 1));
        lineas.add(linea("MP-00001", 1));
        lineas.add(linea("PT-95001", 1));
        lineas.add(linea("AT-95002", "dos"));
        lineas.add(linea("AT-95002", 1.5));
        lineas.add(linea("AT-95002", 0));
        lineas.add(linea("AT-95002", -1));
        lineas.add(linea("AT-95001", 2));
        lineas.add(linea("AT-95001", 8));
        lineas.add(linea("AT-95002", 2));

        var respuesta = enviar(cuerpoConLineas("P", hoy.minusDays(30).format(FORMATO_FECHA), lineas));
        assertThat(respuesta.estado()).isEqualTo(201);
        var body = json.readValue(respuesta.cuerpo(), SalidaPedidoRegistradaDto.class);
        assertThat(body.mensaje()).isEqualTo("Salida registrada: 1 línea(s) registrada(s) y 15 línea(s) rechazada(s)");
        assertThat(body.lineasRechazadas()).containsExactly(
                "Línea 2: el campo Código del artículo es obligatorio",
                "Línea 3: el campo Código del artículo es obligatorio",
                "Línea 4: el campo Código del artículo es obligatorio",
                "Línea 5: el campo Cantidad es obligatorio",
                "Línea 6: el Código del artículo no tiene el formato XX-00000",
                "Línea 7: no existe un artículo con el código AT-99999",
                "Línea 8: el artículo MP-00001 no es un artículo de terceros",
                "Línea 9: el artículo PT-95001 no es un artículo de terceros",
                "Línea 10: la Cantidad debe ser un valor numérico",
                "Línea 11: la Cantidad debe ser un número entero",
                "Línea 12: la Cantidad debe ser mayor o igual a 1",
                "Línea 13: la Cantidad debe ser mayor o igual a 1",
                "Línea 14: el artículo AT-95001 ya está en la línea 1",
                "Línea 15: la cantidad solicitada (8) supera las existencias (7) del artículo AT-95001",
                "Línea 16: el artículo AT-95002 ya está en la línea 5");
        assertThat(contarMovimientos()).isEqualTo(1);
        assertThat(existenciasDe("AT-95001")).isEqualByComparingTo("7");
        assertThat(existenciasDe("AT-95002")).isEqualByComparingTo("6");
    }

    @Test
    void deberia_responder_422_y_conservar_el_saldo_si_todas_son_invalidas() {
        var respuesta = enviar(cuerpoConLineas("PED", hoy.format(FORMATO_FECHA), List.of(
                linea("AT-95001", "1E+131072"), linea("AT-95001", 2),
                linea("AT-95002", "texto"), linea("AT-95002", 2))));
        assertThat(respuesta.estado()).isEqualTo(422);
        var body = json.readValue(respuesta.cuerpo(), SalidaPedidoRechazadaDto.class);
        assertThat(body.codigo()).isEqualTo(422);
        assertThat(body.mensaje()).isEqualTo("No se registró ninguna salida. Revise las líneas rechazadas");
        assertThat(body.lineasRechazadas()).containsExactly(
                "Línea 1: la cantidad solicitada (1E+131072) supera las existencias (10) del artículo AT-95001",
                "Línea 2: el artículo AT-95001 ya está en la línea 1",
                "Línea 3: la Cantidad debe ser un valor numérico",
                "Línea 4: el artículo AT-95002 ya está en la línea 3");
        assertThat(contarMovimientos()).isZero();
        assertThat(existenciasDe("AT-95001")).isEqualByComparingTo("10");
        assertThat(existenciasDe("AT-95002")).isEqualByComparingTo("6");
    }

    @Test
    void deberia_rechazar_referencia_ausente_nula_vacia_o_demasiado_larga() {
        verificarError(enviar(null), 400, "El campo Referencia del pedido es obligatorio");
        var cuerpo = cuerpoConLineas(null, hoy.format(FORMATO_FECHA), List.of(linea("AT-95001", 1)));
        verificarError(enviar(cuerpo), 400, "El campo Referencia del pedido es obligatorio");
        cuerpo.remove("referenciaPedido");
        verificarError(enviar(cuerpo), 400, "El campo Referencia del pedido es obligatorio");
        cuerpo.put("referenciaPedido", "");
        verificarError(enviar(cuerpo), 400, "El campo Referencia del pedido es obligatorio");
        cuerpo.put("referenciaPedido", "P".repeat(31));
        verificarError(enviar(cuerpo), 400, "El campo Referencia del pedido no puede superar 30 caracteres");
        verificarSinEscrituras();
    }

    @Test
    void deberia_rechazar_fechas_ausentes_vacias_invalidas_futuras_y_antiguas() {
        var cuerpo = cuerpoConLineas("PED", "", List.of(linea("AT-95001", 1)));
        verificarError(enviar(cuerpo), 400, "El campo Fecha es obligatorio");
        cuerpo.remove("fecha");
        verificarError(enviar(cuerpo), 400, "El campo Fecha es obligatorio");
        for (String invalida : List.of("31/02/2026", "2026-12-02")) {
            cuerpo.put("fecha", invalida);
            verificarError(enviar(cuerpo), 400, "La Fecha no tiene el formato DD/MM/AAAA");
        }
        cuerpo.put("fecha", hoy.plusDays(1).format(FORMATO_FECHA));
        verificarError(enviar(cuerpo), 400, "La Fecha no puede ser posterior a la fecha actual");
        cuerpo.put("fecha", hoy.minusDays(31).format(FORMATO_FECHA));
        verificarError(enviar(cuerpo), 400, "La Fecha no puede tener más de 30 días de antigüedad");
        verificarSinEscrituras();
    }

    @Test
    void deberia_validar_los_limites_del_arreglo_y_aceptar_cincuenta_lineas() {
        var cuerpo = cuerpoConLineas("PED", hoy.format(FORMATO_FECHA), null);
        verificarError(enviar(cuerpo), 400, "Debe incluir al menos un artículo");
        cuerpo.remove("lineas");
        verificarError(enviar(cuerpo), 400, "Debe incluir al menos un artículo");
        cuerpo.put("lineas", List.of());
        verificarError(enviar(cuerpo), 400, "Debe incluir al menos un artículo");
        cuerpo.put("lineas", Collections.nCopies(51, linea("AT-95001", 1)));
        verificarError(enviar(cuerpo), 400, "La solicitud supera el máximo de 50 líneas");
        verificarSinEscrituras();

        cuerpo.put("lineas", Collections.nCopies(50, linea("AT-95001", 1)));
        var respuesta = enviar(cuerpo);
        assertThat(respuesta.estado()).isEqualTo(201);
        var body = json.readValue(respuesta.cuerpo(), SalidaPedidoRegistradaDto.class);
        assertThat(body.mensaje()).isEqualTo("Salida registrada: 1 línea(s) registrada(s) y 49 línea(s) rechazada(s)");
        assertThat(body.lineasRechazadas()).hasSize(49)
                .endsWith("Línea 50: el artículo AT-95001 ya está en la línea 1");
        assertThat(contarMovimientos()).isEqualTo(1);
    }

    @Test
    void deberia_aceptar_enteros_grandes_y_referencias_repetidas_entre_pedidos() {
        jdbc.update("UPDATE articulo SET existencias = 2147483650 WHERE codigo = 'AT-95001'");
        String fecha = hoy.format(FORMATO_FECHA);
        assertThat(enviarEnRuta("/inventario/salidas/pedidos/productos-terminados",
                cuerpoConLineas("PED", fecha, List.of(linea("PT-95001", 1)))).estado()).isEqualTo(201);
        assertThat(enviar(cuerpoConLineas("PED", fecha,
                List.of(linea("AT-95001", 2147483649L)))).estado()).isEqualTo(201);
        assertThat(enviar(cuerpoConLineas("PED", fecha, List.of(linea("AT-95001", "1")))).estado()).isEqualTo(201);
        var movimientos = jdbc.queryForList("SELECT referencia, solicitud_id, cantidad FROM movimiento ORDER BY id");
        assertThat(movimientos).hasSize(3).allSatisfy(m -> assertThat(m.get("referencia")).isEqualTo("PED"));
        assertThat(movimientos).extracting(m -> m.get("solicitud_id")).doesNotContainNull().doesNotHaveDuplicates();
        assertThat((BigDecimal) movimientos.get(1).get("cantidad")).isEqualByComparingTo("2147483649");
        assertThat(existenciasDe("AT-95001")).isEqualByComparingTo("0");
    }

    @Test
    void deberia_evitar_sobreventa_con_solicitudes_concurrentes() throws Exception {
        var cuerpo = cuerpoConLineas("PED", hoy.format(FORMATO_FECHA), List.of(linea("AT-95001", 6)));
        assertThat(enviarConcurrentes(cuerpo, cuerpo)).containsExactlyInAnyOrder(201, 422);
        assertThat(contarMovimientos()).isEqualTo(1);
        assertThat(existenciasDe("AT-95001")).isEqualByComparingTo("4");
    }

    @Test
    void deberia_bloquear_en_orden_aunque_los_json_tengan_orden_inverso() throws Exception {
        String fecha = hoy.format(FORMATO_FECHA);
        var primera = cuerpoConLineas("PED-A", fecha, List.of(linea("AT-95001", 2), linea("AT-95002", 1)));
        var segunda = cuerpoConLineas("PED-B", fecha, List.of(linea("AT-95002", 2), linea("AT-95001", 3)));
        assertThat(enviarConcurrentes(primera, segunda)).containsExactly(201, 201);
        assertThat(contarMovimientos()).isEqualTo(4);
        assertThat(existenciasDe("AT-95001")).isEqualByComparingTo("5");
        assertThat(existenciasDe("AT-95002")).isEqualByComparingTo("3");
    }

    @Test
    void deberia_revertir_todas_las_escrituras_si_falla_el_segundo_movimiento() {
        jdbc.execute("ALTER TABLE movimiento ADD CONSTRAINT ck_hu05_prueba CHECK (cantidad <> 3)");
        try {
            var respuesta = enviar(cuerpoConLineas("PED", hoy.format(FORMATO_FECHA),
                    List.of(linea("AT-95001", 2), linea("AT-95002", 3))));
            assertThat(respuesta.estado()).isEqualTo(500);
            verificarSinEscrituras();
        } finally {
            jdbc.execute("ALTER TABLE movimiento DROP CONSTRAINT ck_hu05_prueba");
        }
    }

    @Test
    void deberia_documentar_en_openapi_las_respuestas_y_el_arreglo_de_terceros() {
        String documento = RestClient.builder().baseUrl("http://localhost:" + puerto).build()
                .get().uri("/v3/api-docs").retrieve().body(String.class);
        var openApi = json.readTree(documento);
        var respuestas = openApi.path("paths").path(RUTA).path("post").path("responses");
        assertThat(respuestas.has("201")).isTrue();
        assertThat(respuestas.has("400")).isTrue();
        assertThat(respuestas.has("422")).isTrue();

        var lineas = openApi.path("components").path("schemas")
                .path("RegistrarSalidaPedidoArticulosTercerosDto").path("properties").path("lineas");
        assertThat(lineas.path("minItems").asInt()).isEqualTo(1);
        assertThat(lineas.path("maxItems").asInt()).isEqualTo(50);
    }

    private List<Integer> enviarConcurrentes(Map<String, Object> primera, Map<String, Object> segunda)
            throws Exception {
        ExecutorService ejecutor = Executors.newFixedThreadPool(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Future<RespuestaHttp> respuestaA = ejecutor.submit(() -> {
                inicio.await();
                return enviar(primera);
            });
            Future<RespuestaHttp> respuestaB = ejecutor.submit(() -> {
                inicio.await();
                return enviar(segunda);
            });
            inicio.countDown();
            return List.of(respuestaA.get(30, TimeUnit.SECONDS).estado(),
                    respuestaB.get(30, TimeUnit.SECONDS).estado());
        } finally {
            ejecutor.shutdownNow();
        }
    }

    private void verificarSinEscrituras() {
        assertThat(contarMovimientos()).isZero();
        assertThat(existenciasDe("AT-95001")).isEqualByComparingTo("10");
        assertThat(existenciasDe("AT-95002")).isEqualByComparingTo("6");
    }

    private Map<String, Object> cuerpoConLineas(String referencia, String fecha, List<Object> lineas) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("referenciaPedido", referencia);
        cuerpo.put("fecha", fecha);
        cuerpo.put("lineas", lineas);
        return cuerpo;
    }

    private Map<String, Object> linea(Object codigo, Object cantidad) {
        Map<String, Object> fila = new LinkedHashMap<>();
        fila.put("codigo", codigo);
        fila.put("cantidad", cantidad);
        return fila;
    }

    private RespuestaHttp enviar(Map<String, Object> cuerpo) {
        return enviarEnRuta(RUTA, cuerpo);
    }

    private RespuestaHttp enviarEnRuta(String ruta, Map<String, Object> cuerpo) {
        RestClient cliente = RestClient.builder().baseUrl("http://localhost:" + puerto).build();
        var peticion = cliente.post().uri(ruta);
        if (cuerpo != null) {
            peticion.contentType(MediaType.APPLICATION_JSON).body(json.writeValueAsString(cuerpo));
        }
        return peticion.exchange((req, res) -> new RespuestaHttp(
                res.getStatusCode().value(),
                new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    }

    private void verificarError(RespuestaHttp respuesta, int estadoEsperado, String mensajeEsperado) {
        assertThat(respuesta.estado()).isEqualTo(estadoEsperado);
        ErrorResponse error = json.readValue(respuesta.cuerpo(), ErrorResponse.class);
        assertThat(error.codigo()).isEqualTo(estadoEsperado);
        assertThat(error.mensaje()).isEqualTo(mensajeEsperado);
    }

    private BigDecimal existenciasDe(String codigo) {
        return jdbc.queryForObject("SELECT existencias FROM articulo WHERE codigo = ?", BigDecimal.class, codigo);
    }

    private int contarMovimientos() {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM movimiento", Integer.class);
        return total == null ? 0 : total;
    }

    private record RespuestaHttp(int estado, String cuerpo) {
    }
}
