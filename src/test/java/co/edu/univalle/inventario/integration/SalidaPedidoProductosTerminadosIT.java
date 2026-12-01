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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
class SalidaPedidoProductosTerminadosIT {

    private static final String RUTA = "/inventario/salidas/pedidos/productos-terminados";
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
                VALUES ('PT-94001', 'Cadena HU04 A', 'PRODUCTO_TERMINADO', 10, 2)
                ON CONFLICT (codigo) DO UPDATE SET existencias = 10
                """);
        jdbc.update("""
                INSERT INTO articulo (codigo, nombre, tipo, existencias, umbral_minimo)
                VALUES ('PT-94002', 'Cuchilla HU04 B', 'PRODUCTO_TERMINADO', 6, 1)
                ON CONFLICT (codigo) DO UPDATE SET existencias = 6
                """);
        jdbc.update("""
                INSERT INTO articulo (codigo, nombre, tipo, existencias, umbral_minimo)
                VALUES ('AT-94001', 'Motosierra HU04', 'ARTICULO_TERCEROS', 8, 1)
                ON CONFLICT (codigo) DO UPDATE SET existencias = 8
                """);
        hoy = LocalDate.now(ZoneId.of("America/Bogota"));
    }

    @Test
    void deberia_registrar_salidas_validas_y_descontar_existencias() {
        Map<String, Object> cuerpo = cuerpoConLineas("PED-2026-001", hoy.format(FORMATO_FECHA),
                List.of(linea("PT-94001", 4), linea("PT-94002", 2)));

        RespuestaHttp respuesta = enviar(cuerpo);
        assertThat(respuesta.estado()).isEqualTo(201);

        SalidaPedidoRegistradaDto body = json.readValue(respuesta.cuerpo(), SalidaPedidoRegistradaDto.class);
        assertThat(body.mensaje()).isEqualTo("Salida registrada: 2 línea(s) registrada(s) y 0 línea(s) rechazada(s)");
        assertThat(body.lineasRechazadas()).isEmpty();

        var movimientos = jdbc.queryForList("""
                SELECT tipo, origen, cantidad, fecha, referencia, solicitud_id, fecha_registro
                FROM movimiento ORDER BY id
                """);
        assertThat(movimientos).hasSize(2);
        assertThat(movimientos.get(0).get("solicitud_id")).isEqualTo(movimientos.get(1).get("solicitud_id"));
        assertThat(movimientos.get(0).get("tipo")).isEqualTo("Salida");
        assertThat(movimientos.get(0).get("origen")).isEqualTo("Pedido");
        assertThat((BigDecimal) movimientos.get(0).get("cantidad")).isEqualByComparingTo("4");
        assertThat(((Date) movimientos.get(0).get("fecha")).toLocalDate()).isEqualTo(hoy);
        assertThat(movimientos.get(0).get("referencia")).isEqualTo("PED-2026-001");
        assertThat(movimientos.get(0).get("fecha_registro")).isNotNull();

        assertThat(existenciasDe("PT-94001")).isEqualByComparingTo("6");
        assertThat(existenciasDe("PT-94002")).isEqualByComparingTo("4");
    }

    @Test
    void deberia_procesar_exito_parcial_y_validar_subcriterios_7_1_a_7_5() {
        List<Object> lineas = new ArrayList<>();
        lineas.add(linea("PT-94001", 3));
        lineas.add(linea("", 2));
        lineas.add(linea("PT-94002", null));
        lineas.add(linea("PT-12", 1));
        lineas.add(linea("PT-99999", 1));
        lineas.add(linea("MP-00001", 1));
        lineas.add(linea("AT-94001", 1));
        lineas.add(linea("PT-94002", "dos"));
        lineas.add(linea("PT-94002", 1.5));
        lineas.add(linea("PT-94002", 0));
        lineas.add(linea("PT-94002", 20));
        lineas.add(linea("PT-94001", 2));
        lineas.add(null);

        Map<String, Object> cuerpo = cuerpoConLineas("PED-PARCIAL-01", hoy.minusDays(30).format(FORMATO_FECHA), lineas);

        RespuestaHttp respuesta = enviar(cuerpo);
        assertThat(respuesta.estado()).isEqualTo(201);

        SalidaPedidoRegistradaDto body = json.readValue(respuesta.cuerpo(), SalidaPedidoRegistradaDto.class);
        assertThat(body.mensaje()).isEqualTo("Salida registrada: 1 línea(s) registrada(s) y 12 línea(s) rechazada(s)");
        assertThat(body.lineasRechazadas()).containsExactly(
                "Línea 2: el campo Código del artículo es obligatorio",
                "Línea 3: el campo Cantidad es obligatorio",
                "Línea 4: el Código del artículo no tiene el formato XX-00000",
                "Línea 5: no existe un artículo con el código PT-99999",
                "Línea 6: el artículo MP-00001 no es un producto terminado",
                "Línea 7: el artículo AT-94001 no es un producto terminado",
                "Línea 8: la Cantidad debe ser un valor numérico",
                "Línea 9: la Cantidad debe ser un número entero",
                "Línea 10: la Cantidad debe ser mayor o igual a 1",
                "Línea 11: la cantidad solicitada (20) supera las existencias (6) del artículo PT-94002",
                "Línea 12: el artículo PT-94001 ya está en la línea 1",
                "Línea 13: el campo Código del artículo es obligatorio");

        assertThat(contarMovimientos()).isEqualTo(1);
        assertThat(existenciasDe("PT-94001")).isEqualByComparingTo("7");
        assertThat(existenciasDe("PT-94002")).isEqualByComparingTo("6");
    }

    @Test
    void deberia_responder_400_sin_registrar_cuando_todas_las_lineas_son_rechazadas() {
        Map<String, Object> cuerpo = cuerpoConLineas("PED-FALLO", hoy.format(FORMATO_FECHA),
                List.of(linea("PT-94001", 99), linea("PT-99999", 1)));

        RespuestaHttp respuesta = enviar(cuerpo);
        assertThat(respuesta.estado()).isEqualTo(400);

        SalidaPedidoRechazadaDto body = json.readValue(respuesta.cuerpo(), SalidaPedidoRechazadaDto.class);
        assertThat(body.codigo()).isEqualTo(400);
        assertThat(body.mensaje()).isEqualTo("No se registró ninguna salida. Revise las líneas rechazadas");
        assertThat(body.lineasRechazadas()).containsExactly(
                "Línea 1: la cantidad solicitada (99) supera las existencias (10) del artículo PT-94001",
                "Línea 2: no existe un artículo con el código PT-99999");

        assertThat(contarMovimientos()).isZero();
        assertThat(existenciasDe("PT-94001")).isEqualByComparingTo("10");
    }

    @Test
    void deberia_rechazar_cabecera_y_limites_de_lineas_sin_registrar_nada() {
        verificarError(enviarCrudo(null), 400, "El campo Referencia del pedido es obligatorio");

        verificarError(enviar(cuerpoConLineas("", hoy.format(FORMATO_FECHA), List.of(linea("PT-94001", 1)))),
                400, "El campo Referencia del pedido es obligatorio");

        verificarError(enviar(cuerpoConLineas("PED-1", "", List.of(linea("PT-94001", 1)))),
                400, "El campo Fecha es obligatorio");

        verificarError(enviar(cuerpoConLineas("P".repeat(31), hoy.format(FORMATO_FECHA),
                List.of(linea("PT-94001", 1)))),
                400, "El campo Referencia del pedido no puede superar 30 caracteres");

        verificarError(enviar(cuerpoConLineas("PED-1", "31/02/2026", List.of(linea("PT-94001", 1)))),
                400, "La Fecha no tiene el formato DD/MM/AAAA");

        verificarError(enviar(cuerpoConLineas("PED-1", hoy.plusDays(1).format(FORMATO_FECHA),
                List.of(linea("PT-94001", 1)))),
                400, "La Fecha no puede ser posterior a la fecha actual");

        verificarError(enviar(cuerpoConLineas("PED-1", hoy.minusDays(31).format(FORMATO_FECHA),
                List.of(linea("PT-94001", 1)))),
                400, "La Fecha no puede tener más de 30 días de antigüedad");

        verificarError(enviar(cuerpoConLineas("PED-1", hoy.format(FORMATO_FECHA), List.of())),
                400, "Debe incluir al menos un artículo");

        List<Object> exceso = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            exceso.add(linea("PT-94001", 1));
        }
        verificarError(enviar(cuerpoConLineas("PED-1", hoy.format(FORMATO_FECHA), exceso)),
                400, "La solicitud supera el máximo de 50 líneas");

        assertThat(contarMovimientos()).isZero();
    }

    @Test
    void deberia_permitir_referencia_repetida_en_solicitudes_distintas_para_backorder() {
        Map<String, Object> primera = cuerpoConLineas("PED-BACKORDER-01", hoy.format(FORMATO_FECHA),
                List.of(linea("PT-94001", 4)));
        Map<String, Object> segunda = cuerpoConLineas("PED-BACKORDER-01", hoy.format(FORMATO_FECHA),
                List.of(linea("PT-94001", 3)));

        assertThat(enviar(primera).estado()).isEqualTo(201);
        assertThat(enviar(segunda).estado()).isEqualTo(201);

        var movimientos = jdbc.queryForList(
                "SELECT referencia, solicitud_id, cantidad FROM movimiento ORDER BY id");
        assertThat(movimientos).hasSize(2);
        assertThat(movimientos.get(0).get("referencia")).isEqualTo("PED-BACKORDER-01");
        assertThat(movimientos.get(1).get("referencia")).isEqualTo("PED-BACKORDER-01");
        assertThat(movimientos.get(0).get("solicitud_id")).isNotEqualTo(movimientos.get(1).get("solicitud_id"));
        assertThat(existenciasDe("PT-94001")).isEqualByComparingTo("3");
    }

    @Test
    void deberia_evitar_deadlock_con_solicitudes_concurrentes_en_orden_inverso() throws Exception {
        ExecutorService ejecutor = Executors.newFixedThreadPool(2);
        CountDownLatch inicio = new CountDownLatch(1);
        try {
            Future<RespuestaHttp> primera = ejecutor.submit(() -> {
                inicio.await();
                return enviar(cuerpoConLineas("PED-CONC-1", hoy.format(FORMATO_FECHA),
                        List.of(linea("PT-94001", 2), linea("PT-94002", 1))));
            });
            Future<RespuestaHttp> segunda = ejecutor.submit(() -> {
                inicio.await();
                return enviar(cuerpoConLineas("PED-CONC-2", hoy.format(FORMATO_FECHA),
                        List.of(linea("PT-94002", 2), linea("PT-94001", 3))));
            });
            inicio.countDown();

            assertThat(primera.get().estado()).isEqualTo(201);
            assertThat(segunda.get().estado()).isEqualTo(201);
        } finally {
            ejecutor.shutdownNow();
        }

        assertThat(existenciasDe("PT-94001")).isEqualByComparingTo("5");
        assertThat(existenciasDe("PT-94002")).isEqualByComparingTo("3");
        assertThat(contarMovimientos()).isEqualTo(4);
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
        return enviarCrudo(json.writeValueAsString(cuerpo));
    }

    private RespuestaHttp enviarCrudo(String cuerpoJson) {
        RestClient cliente = RestClient.builder().baseUrl("http://localhost:" + puerto).build();
        var peticion = cliente.post().uri(RUTA);
        if (cuerpoJson != null) {
            peticion.contentType(MediaType.APPLICATION_JSON).body(cuerpoJson);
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
