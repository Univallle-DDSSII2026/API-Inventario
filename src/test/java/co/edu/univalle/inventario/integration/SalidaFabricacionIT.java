package co.edu.univalle.inventario.integration;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.inventario.dto.ErrorResponse;
import co.edu.univalle.inventario.dto.SalidaFabricacionRechazadaDto;
import co.edu.univalle.inventario.dto.SalidaFabricacionRegistradaDto;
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
class SalidaFabricacionIT {

    private static final String RUTA = "/inventario/salidas/fabricacion";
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
        insertarArticulo("MP-95001", "Acero HU12", "MATERIA_PRIMA", "kg", "50");
        insertarArticulo("MP-95002", "Tornillos HU12", "MATERIA_PRIMA", "und", "40");
        insertarArticulo("MP-95003", "Aceite HU12", "MATERIA_PRIMA", "kg", "30");
        insertarArticulo("MP-95005", "Grasa HU12", "MATERIA_PRIMA", "kg", "30");
        insertarArticulo("AT-95001", "Motosierra HU12 A", "ARTICULO_TERCEROS", null, "8");
        insertarArticulo("AT-95002", "Motosierra HU12 B", "ARTICULO_TERCEROS", null, "8");
        insertarArticulo("AT-95003", "Motosierra HU12 C", "ARTICULO_TERCEROS", null, "8");
        insertarArticulo("AT-95004", "Motosierra HU12 D", "ARTICULO_TERCEROS", null, "8");
        insertarArticulo("PT-95001", "Cadena HU12", "PRODUCTO_TERMINADO", null, "5");
        hoy = LocalDate.now(ZoneId.of("America/Bogota"));
    }

    @Test
    void deberia_registrar_salidas_validas_y_descontar_existencias() {
        Map<String, Object> cuerpo = cuerpoConLineas("OF-2026-001", hoy.format(FORMATO_FECHA),
                List.of(linea("MP-95001", 12.5), linea("AT-95001", 3)));

        RespuestaHttp respuesta = enviar(cuerpo);
        assertThat(respuesta.estado()).isEqualTo(201);

        SalidaFabricacionRegistradaDto body = json.readValue(respuesta.cuerpo(), SalidaFabricacionRegistradaDto.class);
        assertThat(body.mensaje()).isEqualTo("Salida registrada: 2 línea(s) registrada(s) y 0 línea(s) rechazada(s)");
        assertThat(body.lineasRechazadas()).isEmpty();

        var movimientos = jdbc.queryForList("""
                SELECT tipo, origen, cantidad, fecha, referencia, solicitud_id, fecha_registro
                FROM movimiento ORDER BY id
                """);
        assertThat(movimientos).hasSize(2);
        assertThat(movimientos.get(0).get("solicitud_id")).isEqualTo(movimientos.get(1).get("solicitud_id"));
        assertThat(movimientos.get(0).get("tipo")).isEqualTo("Salida");
        assertThat(movimientos.get(0).get("origen")).isEqualTo("Fabricación");
        assertThat((BigDecimal) movimientos.get(0).get("cantidad")).isEqualByComparingTo("12.5");
        assertThat(((Date) movimientos.get(0).get("fecha")).toLocalDate()).isEqualTo(hoy);
        assertThat(movimientos.get(0).get("referencia")).isEqualTo("OF-2026-001");
        assertThat(movimientos.get(0).get("fecha_registro")).isNotNull();

        assertThat(existenciasDe("MP-95001")).isEqualByComparingTo("37.5");
        assertThat(existenciasDe("AT-95001")).isEqualByComparingTo("5");
    }

    @Test
    void deberia_procesar_exito_parcial_y_validar_los_criterios_7_a_13() {
        List<Object> lineas = new ArrayList<>();
        lineas.add(linea("MP-95001", 10));
        lineas.add(linea("", 2));
        lineas.add(linea("AT-95001", null));
        lineas.add(linea("MP-12", 1));
        lineas.add(linea("MP-99999", 1));
        lineas.add(linea("PT-95001", 1));
        lineas.add(linea("MP-95001", 1));
        lineas.add(linea("AT-95001", "dos"));
        lineas.add(linea("AT-95002", 1.5));
        lineas.add(linea("AT-95003", 0));
        lineas.add(linea("MP-95002", 2.5));
        lineas.add(linea("MP-95003", 12.345));
        lineas.add(linea("MP-95005", 0));
        lineas.add(linea("AT-95004", 20));
        lineas.add(null);

        RespuestaHttp respuesta = enviar(cuerpoConLineas("OF-PARCIAL-01", hoy.minusDays(30).format(FORMATO_FECHA),
                lineas));
        assertThat(respuesta.estado()).isEqualTo(201);

        SalidaFabricacionRegistradaDto body = json.readValue(respuesta.cuerpo(), SalidaFabricacionRegistradaDto.class);
        assertThat(body.mensaje()).isEqualTo("Salida registrada: 1 línea(s) registrada(s) y 14 línea(s) rechazada(s)");
        assertThat(body.lineasRechazadas()).containsExactly(
                "Línea 2: el campo Código del artículo es obligatorio",
                "Línea 3: el campo Cantidad es obligatorio",
                "Línea 4: el Código del artículo no tiene el formato XX-00000",
                "Línea 5: no existe un artículo con el código MP-99999",
                "Línea 6: el artículo PT-95001 no es una materia prima ni un artículo de terceros",
                "Línea 7: el artículo MP-95001 ya está en la línea 1",
                "Línea 8: la Cantidad debe ser un valor numérico",
                "Línea 9: la Cantidad debe ser un número entero",
                "Línea 10: la Cantidad debe ser mayor o igual a 1",
                "Línea 11: la Cantidad debe ser un número entero",
                "Línea 12: la Cantidad admite máximo 2 decimales",
                "Línea 13: la Cantidad debe ser mayor o igual a 0,01",
                "Línea 14: la cantidad solicitada (20) supera las existencias (8) del artículo AT-95004",
                "Línea 15: el campo Código del artículo es obligatorio");

        assertThat(contarMovimientos()).isEqualTo(1);
        assertThat(existenciasDe("MP-95001")).isEqualByComparingTo("40");
        assertThat(existenciasDe("AT-95001")).isEqualByComparingTo("8");
        assertThat(existenciasDe("AT-95004")).isEqualByComparingTo("8");
    }

    @Test
    void deberia_responder_400_sin_registrar_cuando_todas_las_lineas_son_rechazadas() {
        Map<String, Object> cuerpo = cuerpoConLineas("OF-FALLO", hoy.format(FORMATO_FECHA),
                List.of(linea("MP-95001", 99), linea("MP-99999", 1)));

        RespuestaHttp respuesta = enviar(cuerpo);
        assertThat(respuesta.estado()).isEqualTo(400);

        SalidaFabricacionRechazadaDto body = json.readValue(respuesta.cuerpo(), SalidaFabricacionRechazadaDto.class);
        assertThat(body.codigo()).isEqualTo(400);
        assertThat(body.mensaje()).isEqualTo("No se registró ninguna salida. Revise las líneas rechazadas");
        assertThat(body.lineasRechazadas()).containsExactly(
                "Línea 1: la cantidad solicitada (99) supera las existencias (50) del artículo MP-95001",
                "Línea 2: no existe un artículo con el código MP-99999");

        assertThat(contarMovimientos()).isZero();
        assertThat(existenciasDe("MP-95001")).isEqualByComparingTo("50");
    }

    @Test
    void deberia_rechazar_cabecera_y_limites_de_lineas_sin_registrar_nada() {
        verificarError(enviarCrudo(null), 400, "El campo Referencia de fabricación es obligatorio");

        verificarError(enviar(cuerpoConLineas("", hoy.format(FORMATO_FECHA), List.of(linea("MP-95001", 1)))),
                400, "El campo Referencia de fabricación es obligatorio");

        verificarError(enviar(cuerpoConLineas("OF-1", "", List.of(linea("MP-95001", 1)))),
                400, "El campo Fecha es obligatorio");

        verificarError(enviar(cuerpoConLineas("OF-1", "31/02/2026", List.of(linea("MP-95001", 1)))),
                400, "La Fecha no tiene el formato DD/MM/AAAA");

        verificarError(enviar(cuerpoConLineas("OF-1", hoy.plusDays(1).format(FORMATO_FECHA),
                List.of(linea("MP-95001", 1)))),
                400, "La Fecha no puede ser posterior a la fecha actual");

        verificarError(enviar(cuerpoConLineas("OF-1", hoy.minusDays(31).format(FORMATO_FECHA),
                List.of(linea("MP-95001", 1)))),
                400, "La Fecha no puede tener más de 30 días de antigüedad");

        verificarError(enviar(cuerpoConLineas("O".repeat(31), hoy.format(FORMATO_FECHA),
                List.of(linea("MP-95001", 1)))),
                400, "El campo Referencia de fabricación no puede superar 30 caracteres");

        verificarError(enviar(cuerpoConLineas("OF-1", hoy.format(FORMATO_FECHA), List.of())),
                400, "Debe incluir al menos un artículo");

        List<Object> exceso = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            exceso.add(linea("MP-95001", 1));
        }
        verificarError(enviar(cuerpoConLineas("OF-1", hoy.format(FORMATO_FECHA), exceso)),
                400, "La solicitud supera el máximo de 50 líneas");

        assertThat(contarMovimientos()).isZero();
    }

    @Test
    void deberia_permitir_referencia_repetida_en_solicitudes_distintas() {
        Map<String, Object> primera = cuerpoConLineas("OF-REPETIDA-01", hoy.format(FORMATO_FECHA),
                List.of(linea("AT-95001", 3)));
        Map<String, Object> segunda = cuerpoConLineas("OF-REPETIDA-01", hoy.format(FORMATO_FECHA),
                List.of(linea("AT-95001", 2)));

        assertThat(enviar(primera).estado()).isEqualTo(201);
        assertThat(enviar(segunda).estado()).isEqualTo(201);

        var movimientos = jdbc.queryForList(
                "SELECT referencia, solicitud_id, cantidad FROM movimiento ORDER BY id");
        assertThat(movimientos).hasSize(2);
        assertThat(movimientos.get(0).get("referencia")).isEqualTo("OF-REPETIDA-01");
        assertThat(movimientos.get(1).get("referencia")).isEqualTo("OF-REPETIDA-01");
        assertThat(movimientos.get(0).get("solicitud_id")).isNotEqualTo(movimientos.get(1).get("solicitud_id"));
        assertThat(existenciasDe("AT-95001")).isEqualByComparingTo("3");
    }

    private void insertarArticulo(String codigo, String nombre, String tipo, String unidad, String existencias) {
        jdbc.update("""
                INSERT INTO articulo (codigo, nombre, tipo, unidad_medida, existencias, umbral_minimo)
                VALUES (?, ?, ?, ?, ?, 0)
                ON CONFLICT (codigo) DO UPDATE SET existencias = EXCLUDED.existencias
                """, codigo, nombre, tipo, unidad, new BigDecimal(existencias));
    }

    private Map<String, Object> cuerpoConLineas(String referencia, String fecha, List<Object> lineas) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("referenciaFabricacion", referencia);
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