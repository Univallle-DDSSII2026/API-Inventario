package co.edu.univalle.inventario.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;

/**
 * Prueba HU_CUTIT_17 de punta a punta: una salida que deja un artículo en "Stock bajo" crea la notificación, la
 * envía a una API de Notificaciones falsa y la reintenta cuando esa API falla. El intervalo de reintento se acorta a
 * 2 segundos para no esperar 5 minutos.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("it")
class NotificacionStockBajoIT {

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final long ESPERA_MAXIMA_MS = 30_000;

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgres:17.9-alpine"));

    /** Cuerpos que recibió la API de Notificaciones falsa. */
    private static final List<String> CUERPOS = new CopyOnWriteArrayList<>();

    /** Llaves (cabecera X-API-Key) con las que llegaron las solicitudes. */
    private static final List<String> LLAVES = new CopyOnWriteArrayList<>();

    /** Cuántas solicitudes más debe rechazar con HTTP 500 antes de empezar a confirmar con 201. */
    private static final AtomicInteger FALLOS_PENDIENTES = new AtomicInteger();

    private static HttpServer notificaciones;

    static {
        POSTGRES.start();
        iniciarNotificacionesFalsa();
    }

    private final JsonMapper json = JsonMapper.builder().build();

    @Autowired
    private JdbcTemplate jdbc;

    @Value("${local.server.port}")
    private int puerto;

    private String hoy;

    private static void iniciarNotificacionesFalsa() {
        try {
            notificaciones = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo iniciar la API de Notificaciones falsa", e);
        }
        notificaciones.createContext("/notificaciones", intercambio -> {
            CUERPOS.add(new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            LLAVES.add(intercambio.getRequestHeaders().getFirst("X-API-Key"));
            int estado = FALLOS_PENDIENTES.getAndUpdate(restantes -> Math.max(0, restantes - 1)) > 0 ? 500 : 201;
            byte[] respuesta = "{\"mensaje\":\"ok\"}".getBytes(StandardCharsets.UTF_8);
            intercambio.sendResponseHeaders(estado, respuesta.length);
            intercambio.getResponseBody().write(respuesta);
            intercambio.close();
        });
        notificaciones.start();
    }

    @DynamicPropertySource
    static void propiedades(DynamicPropertyRegistry registro) {
        registro.add("notificaciones.url", () -> "http://127.0.0.1:" + notificaciones.getAddress().getPort());
        registro.add("notificaciones.api-key", () -> "llave-de-prueba-it");
        registro.add("notificaciones.reintentos.intervalo-segundos", () -> "2");
        registro.add("notificaciones.reintentos.revision-segundos", () -> "1");
    }

    @BeforeEach
    void preparar() {
        jdbc.update("DELETE FROM notificacion");
        jdbc.update("DELETE FROM movimiento");
        CUERPOS.clear();
        LLAVES.clear();
        FALLOS_PENDIENTES.set(0);
        insertarArticulo("PT-98101", "Cadena HU17", "PRODUCTO_TERMINADO", null, "10", "8");
        insertarArticulo("PT-98102", "Cuchilla HU17", "PRODUCTO_TERMINADO", null, "4", "8");
        insertarArticulo("PT-98103", "Lima HU17", "PRODUCTO_TERMINADO", null, "10", "5");
        insertarArticulo("MP-98101", "Acero HU17 A", "MATERIA_PRIMA", "kg", "20", "10");
        insertarArticulo("MP-98102", "Acero HU17 B", "MATERIA_PRIMA", "kg", "20", "10");
        insertarArticulo("MP-98103", "Acero HU17 C", "MATERIA_PRIMA", "kg", "20", "10");
        hoy = LocalDate.now(ZoneId.of("America/Bogota")).format(FORMATO_FECHA);
    }

    @Test
    void deberia_guardar_enviada_y_enviar_a_notificaciones_cuando_un_pedido_deja_el_articulo_en_stock_bajo() {
        RespuestaHttp respuesta = salidaPorPedido("PED-HU17-01", List.of(linea("PT-98101", 5)));
        assertThat(respuesta.estado()).isEqualTo(201);

        List<Map<String, Object>> filas = esperar("PT-98101", n -> n.size() == 1 && "Enviada".equals(estado(n, 0)));

        Map<String, Object> notificacion = filas.get(0);
        assertThat(notificacion.get("intentos")).isEqualTo(1);
        assertThat(notificacion.get("fecha_envio")).isNotNull();
        assertThat(notificacion.get("fecha_ultimo_intento")).isNotNull();
        assertThat((String) notificacion.get("contenido"))
                .contains("\"rolDestino\":\"Supervisor de producción\"")
                .contains("\"tipo\":\"Producto terminado\"")
                .contains("\"origenSalida\":\"Pedido\"")
                .contains("\"referencia\":\"PED-HU17-01\"")
                .contains("\"mensaje\":\"Stock bajo: el artículo PT-98101 – Cadena HU17 quedó con 5 y su umbral "
                        + "mínimo es 8. Faltante: 3\"");
        assertThat(CUERPOS).hasSize(1);
        assertThat(CUERPOS.get(0)).contains("\"tipo\":\"STOCK_BAJO_PRODUCTO\"", "\"evento\":\"DETECTADA\"",
                "\"productoId\":\"PT-98101\"", "\"stockActual\":5", "\"stockMinimo\":8");
        assertThat(LLAVES).containsExactly("llave-de-prueba-it");
        assertThat(existenciasDe("PT-98101")).isEqualByComparingTo("5");
    }

    @Test
    void no_deberia_notificar_si_el_articulo_ya_estaba_en_stock_bajo() {
        RespuestaHttp respuesta = salidaPorPedido("PED-HU17-02", List.of(linea("PT-98102", 1)));

        assertThat(respuesta.estado()).isEqualTo(201);
        assertThat(existenciasDe("PT-98102")).isEqualByComparingTo("3");
        assertThat(contarNotificaciones()).isZero();
        assertThat(CUERPOS).isEmpty();
    }

    @Test
    void no_deberia_notificar_si_el_articulo_sigue_en_estado_normal() {
        RespuestaHttp respuesta = salidaPorPedido("PED-HU17-03", List.of(linea("PT-98103", 5)));

        assertThat(respuesta.estado()).isEqualTo(201);
        assertThat(contarNotificaciones()).isZero();
    }

    @Test
    void no_deberia_notificar_cuando_el_articulo_pasa_a_stock_bajo_por_un_cambio_de_umbral() {
        RespuestaHttp respuesta = definirUmbral("PT-98103", "{\"umbralMinimo\":50}");

        assertThat(respuesta.estado()).isEqualTo(200);
        assertThat(contarNotificaciones()).isZero();
        assertThat(CUERPOS).isEmpty();
    }

    @Test
    void deberia_reintentar_y_pasar_de_pendiente_a_enviada_si_un_reintento_es_confirmado() {
        FALLOS_PENDIENTES.set(1);

        RespuestaHttp respuesta = salidaPorFabricacion("OF-HU17-01", List.of(linea("MP-98101", 12.5)));
        assertThat(respuesta.estado()).isEqualTo(201);

        List<Map<String, Object>> filas = esperar("MP-98101", n -> n.size() == 1 && "Enviada".equals(estado(n, 0)));

        Map<String, Object> notificacion = filas.get(0);
        assertThat(notificacion.get("intentos")).isEqualTo(2);
        assertThat(notificacion.get("fecha_envio")).isNotNull();
        assertThat((String) notificacion.get("contenido"))
                .contains("\"tipo\":\"Materia prima\"", "\"unidadMedida\":\"kg\"", "\"origenSalida\":\"Fabricación\"",
                        "\"referencia\":\"OF-HU17-01\"", "\"existencias\":7.5", "\"faltante\":2.5");
        assertThat(CUERPOS).hasSize(2);
        assertThat(CUERPOS.get(1)).isEqualTo(CUERPOS.get(0));
    }

    @Test
    void deberia_quedar_no_enviada_y_conservar_la_salida_si_fallan_el_envio_y_los_tres_reintentos() {
        FALLOS_PENDIENTES.set(Integer.MAX_VALUE);

        RespuestaHttp respuesta = salidaPorFabricacion("OF-HU17-02", List.of(linea("MP-98102", 15)));
        assertThat(respuesta.estado()).isEqualTo(201);

        List<Map<String, Object>> filas = esperar("MP-98102", n -> n.size() == 1 && "No enviada".equals(estado(n, 0)));

        Map<String, Object> notificacion = filas.get(0);
        assertThat(notificacion.get("intentos")).isEqualTo(4);
        assertThat(notificacion.get("fecha_ultimo_intento")).isNotNull();
        assertThat(notificacion.get("fecha_envio")).isNull();
        assertThat(CUERPOS).hasSize(4);
        assertThat(existenciasDe("MP-98102")).isEqualByComparingTo("5");
        assertThat(contarMovimientos()).isEqualTo(1);
    }

    @Test
    void deberia_enviar_una_notificacion_por_cada_articulo_que_la_misma_solicitud_deja_en_stock_bajo() {
        RespuestaHttp respuesta = salidaPorFabricacion("OF-HU17-03",
                List.of(linea("MP-98101", 12), linea("MP-98102", 15), linea("MP-98103", 2)));
        assertThat(respuesta.estado()).isEqualTo(201);

        esperar("MP-98101", n -> n.size() == 1 && "Enviada".equals(estado(n, 0)));
        esperar("MP-98102", n -> n.size() == 1 && "Enviada".equals(estado(n, 0)));

        assertThat(contarNotificaciones()).isEqualTo(2);
        assertThat(notificacionesDe("MP-98103")).isEmpty();
        assertThat(CUERPOS).hasSize(2);
    }

    private static String estado(List<Map<String, Object>> filas, int indice) {
        return (String) filas.get(indice).get("estado");
    }

    private List<Map<String, Object>> notificacionesDe(String codigo) {
        return jdbc.queryForList("""
                SELECT n.estado, n.contenido, n.cuerpo_envio, n.intentos, n.fecha_creacion,
                       n.fecha_ultimo_intento, n.fecha_envio
                FROM notificacion n JOIN articulo a ON a.id = n.articulo_id
                WHERE a.codigo = ? ORDER BY n.id
                """, codigo);
    }

    /** Espera, sin pasar de 30 segundos, a que las notificaciones del artículo cumplan la condición. */
    private List<Map<String, Object>> esperar(String codigo, Predicate<List<Map<String, Object>>> condicion) {
        long limite = System.currentTimeMillis() + ESPERA_MAXIMA_MS;
        List<Map<String, Object>> filas = notificacionesDe(codigo);
        while (!condicion.test(filas) && System.currentTimeMillis() < limite) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            filas = notificacionesDe(codigo);
        }
        assertThat(condicion.test(filas)).as("estado de las notificaciones de %s: %s", codigo, filas).isTrue();
        return filas;
    }

    private void insertarArticulo(String codigo, String nombre, String tipo, String unidad, String existencias,
            String umbral) {
        jdbc.update("""
                INSERT INTO articulo (codigo, nombre, tipo, unidad_medida, existencias, umbral_minimo)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (codigo) DO UPDATE
                SET existencias = EXCLUDED.existencias, umbral_minimo = EXCLUDED.umbral_minimo
                """, codigo, nombre, tipo, unidad, new BigDecimal(existencias), new BigDecimal(umbral));
    }

    private Map<String, Object> linea(String codigo, Object cantidad) {
        Map<String, Object> fila = new LinkedHashMap<>();
        fila.put("codigo", codigo);
        fila.put("cantidad", cantidad);
        return fila;
    }

    private RespuestaHttp salidaPorPedido(String referencia, List<Map<String, Object>> lineas) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("referenciaPedido", referencia);
        cuerpo.put("fecha", hoy);
        cuerpo.put("lineas", lineas);
        return enviar(HttpMethod.POST, "/inventario/salidas/pedidos/productos-terminados",
                json.writeValueAsString(cuerpo));
    }

    private RespuestaHttp salidaPorFabricacion(String referencia, List<Map<String, Object>> lineas) {
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("referenciaFabricacion", referencia);
        cuerpo.put("fecha", hoy);
        cuerpo.put("lineas", lineas);
        return enviar(HttpMethod.POST, "/inventario/salidas/fabricacion", json.writeValueAsString(cuerpo));
    }

    private RespuestaHttp definirUmbral(String codigo, String cuerpoJson) {
        return enviar(HttpMethod.PUT, "/inventario/articulos/" + codigo + "/umbral", cuerpoJson);
    }

    private RespuestaHttp enviar(HttpMethod metodo, String ruta, String cuerpoJson) {
        RestClient cliente = RestClient.builder().baseUrl("http://localhost:" + puerto).build();
        var peticion = cliente.method(metodo).uri(ruta).contentType(MediaType.APPLICATION_JSON).body(cuerpoJson);
        return peticion.exchange((req, res) -> new RespuestaHttp(
                res.getStatusCode().value(),
                new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    }

    private BigDecimal existenciasDe(String codigo) {
        return jdbc.queryForObject("SELECT existencias FROM articulo WHERE codigo = ?", BigDecimal.class, codigo);
    }

    private int contarNotificaciones() {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM notificacion", Integer.class);
        return total == null ? 0 : total;
    }

    private int contarMovimientos() {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM movimiento", Integer.class);
        return total == null ? 0 : total;
    }

    private record RespuestaHttp(int estado, String cuerpo) {
    }
}
