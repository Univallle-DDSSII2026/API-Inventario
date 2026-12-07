package co.edu.univalle.inventario.integration;

import static org.assertj.core.api.Assertions.assertThat;

import co.edu.univalle.inventario.dto.ErrorResponse;
import co.edu.univalle.inventario.dto.HistorialMovimientosDto;
import co.edu.univalle.inventario.dto.MovimientoHistorialDto;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
class ConsultaMovimientosIT {

    private static final String RUTA = "/inventario/articulos/{codigo}/movimientos";
    private static final String CON_MOVIMIENTOS = "MP-97001";
    private static final String PAGINADO = "MP-97002";
    private static final String SIN_MOVIMIENTOS = "MP-97003";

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

    @BeforeEach
    void preparar() {
        jdbc.update("DELETE FROM movimiento WHERE articulo_id IN "
                + "(SELECT id FROM articulo WHERE codigo LIKE 'MP-97%')");
        jdbc.update("DELETE FROM articulo WHERE codigo LIKE 'MP-97%'");
        insertarArticulo(CON_MOVIMIENTOS, "Acero historial HU16");
        insertarArticulo(PAGINADO, "Insumo paginado HU16");
        insertarArticulo(SIN_MOVIMIENTOS, "Insumo sin movimientos HU16");

        insertarMovimiento(CON_MOVIMIENTOS, "Ingreso", "Compra", "12.50", LocalDate.of(2026, 11, 20),
                "FAC-001", "Aceros del Valle S.A.", "8500.50", "2026-11-20T10:00:00Z");
        insertarMovimiento(CON_MOVIMIENTOS, "Ingreso", "Fabricación", "3", LocalDate.of(2026, 11, 25),
                "FAB-001", null, null, "2026-11-25T09:00:00Z");
        insertarMovimiento(CON_MOVIMIENTOS, "Salida", "Pedido", "1.25", LocalDate.of(2026, 11, 25),
                "PED-001", null, null, "2026-11-25T15:00:00Z");
        insertarMovimiento(CON_MOVIMIENTOS, "Salida", "Fabricación", "2", LocalDate.of(2026, 12, 1),
                "FAB-002", null, null, "2026-12-01T08:00:00Z");
    }

    @Test
    void deberia_mostrar_el_historial_ordenado_con_todas_sus_columnas() {
        HistorialMovimientosDto historial = consultar(get(RUTA, CON_MOVIMIENTOS));

        assertThat(historial.codigo()).isEqualTo(CON_MOVIMIENTOS);
        assertThat(historial.nombre()).isEqualTo("Acero historial HU16");
        assertThat(historial.mensaje()).isNull();
        assertThat(historial.pagina()).isEqualTo(1);
        assertThat(historial.totalPaginas()).isEqualTo(1);
        verificarReferencias(historial, "FAB-002", "PED-001", "FAB-001", "FAC-001");

        var filas = historial.movimientos();
        verificarFila(filas.get(0), "01/12/2026", "Salida", "Fabricación", "2", null, null);
        verificarFila(filas.get(1), "25/11/2026", "Salida", "Pedido", "1.25", null, null);
        verificarFila(filas.get(2), "25/11/2026", "Ingreso", "Fabricación", "3", null, null);
        verificarFila(filas.get(3), "20/11/2026", "Ingreso", "Compra", "12.5", "Aceros del Valle S.A.", "8500.50");
    }

    @Test
    void deberia_filtrar_por_rango_de_fechas_incluyendo_los_extremos() {
        verificarReferencias(consultar(get(RUTA + "?fechaDesde={d}&fechaHasta={h}",
                CON_MOVIMIENTOS, "25/11/2026", "25/11/2026")), "PED-001", "FAB-001");
        verificarReferencias(consultar(get(RUTA + "?fechaDesde={d}", CON_MOVIMIENTOS, "01/12/2026")), "FAB-002");
        verificarReferencias(consultar(get(RUTA + "?fechaHasta={h}", CON_MOVIMIENTOS, "20/11/2026")), "FAC-001");
        verificarReferencias(consultar(get(RUTA + "?fechaDesde={d}&fechaHasta={h}",
                CON_MOVIMIENTOS, "21/11/2026", "30/11/2026")), "PED-001", "FAB-001");
    }

    @Test
    void deberia_filtrar_por_tipo_de_movimiento_y_combinarlo_con_las_fechas() {
        verificarReferencias(consultar(get(RUTA + "?tipoMovimiento={t}", CON_MOVIMIENTOS, "Ingreso")),
                "FAB-001", "FAC-001");
        verificarReferencias(consultar(get(RUTA + "?tipoMovimiento={t}", CON_MOVIMIENTOS, "Salida")),
                "FAB-002", "PED-001");
        verificarReferencias(consultar(get(RUTA + "?tipoMovimiento={t}&fechaHasta={h}",
                CON_MOVIMIENTOS, "Salida", "25/11/2026")), "PED-001");
    }

    @Test
    void deberia_incluir_ambos_tipos_cuando_el_tipo_llega_vacio() {
        verificarReferencias(consultar(get(RUTA + "?tipoMovimiento=&fechaDesde=&fechaHasta=", CON_MOVIMIENTOS)),
                "FAB-002", "PED-001", "FAB-001", "FAC-001");
    }

    @Test
    void deberia_informar_cuando_no_hay_movimientos_con_los_filtros() {
        HistorialMovimientosDto sinNinguno = consultar(get(RUTA, SIN_MOVIMIENTOS));
        verificarVacio(sinNinguno, SIN_MOVIMIENTOS, "Insumo sin movimientos HU16");

        HistorialMovimientosDto sinCoincidencias = consultar(get(RUTA + "?tipoMovimiento={t}&fechaHasta={h}",
                CON_MOVIMIENTOS, "Salida", "20/11/2026"));
        verificarVacio(sinCoincidencias, CON_MOVIMIENTOS, "Acero historial HU16");
    }

    @Test
    void deberia_repartir_los_movimientos_en_paginas_de_20() {
        for (int i = 0; i < 25; i++) {
            insertarMovimiento(PAGINADO, "Ingreso", "Fabricación", "1", LocalDate.of(2026, 11, 1).plusDays(i),
                    "FAB-%02d".formatted(i), null, null, "2026-11-01T08:00:00Z");
        }

        HistorialMovimientosDto primera = consultar(get(RUTA, PAGINADO));
        assertThat(primera.pagina()).isEqualTo(1);
        assertThat(primera.totalPaginas()).isEqualTo(2);
        assertThat(primera.movimientos()).hasSize(20);
        assertThat(primera.movimientos().get(0).referencia()).isEqualTo("FAB-24");
        assertThat(primera.movimientos().get(19).referencia()).isEqualTo("FAB-05");

        HistorialMovimientosDto segunda = consultar(get(RUTA + "?pagina={p}", PAGINADO, "2"));
        assertThat(segunda.pagina()).isEqualTo(2);
        assertThat(segunda.totalPaginas()).isEqualTo(2);
        verificarReferencias(segunda, "FAB-04", "FAB-03", "FAB-02", "FAB-01", "FAB-00");

        HistorialMovimientosDto fueraDeRango = consultar(get(RUTA + "?pagina={p}", PAGINADO, "3"));
        assertThat(fueraDeRango.pagina()).isEqualTo(3);
        assertThat(fueraDeRango.totalPaginas()).isEqualTo(2);
        assertThat(fueraDeRango.mensaje()).isNull();
        assertThat(fueraDeRango.movimientos()).isEmpty();
    }

    @Test
    void deberia_mostrar_una_compra_registrada_por_el_endpoint_de_ingresos() {
        String hoy = LocalDate.now(ZoneId.of("America/Bogota")).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        var compra = cliente().post().uri("/inventario/ingresos/compras/materias-primas")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {"codigo":"MP-97003","cantidad":7.5,"fecha":"%s","numeroFactura":"FAC-HU16",
                        "proveedor":"Metales del Pacífico","costoUnitario":9200}
                        """.formatted(hoy))
                .exchange((peticion, respuesta) -> respuesta.getStatusCode().value());
        assertThat(compra).isEqualTo(201);

        HistorialMovimientosDto historial = consultar(get(RUTA, SIN_MOVIMIENTOS));

        assertThat(historial.movimientos()).hasSize(1);
        verificarFila(historial.movimientos().get(0), hoy, "Ingreso", "Compra", "7.5",
                "Metales del Pacífico", "9200.00");
    }

    @Test
    void deberia_rechazar_un_codigo_vacio_mal_formado_o_inexistente() {
        verificarError(get(RUTA, " "), 400, "El campo Código del artículo es obligatorio");
        verificarError(get(RUTA, "MP-123"), 400, "El Código del artículo no tiene el formato XX-00000");
        verificarError(get(RUTA, "MP-99999"), 404, "No existe un artículo con el código MP-99999");
    }

    @ParameterizedTest
    @CsvSource({
        "fechaDesde, 2026-11-01, El campo Fecha desde no tiene el formato DD/MM/AAAA",
        "fechaDesde, 31/02/2026, El campo Fecha desde no tiene el formato DD/MM/AAAA",
        "fechaHasta, 32/01/2026, El campo Fecha hasta no tiene el formato DD/MM/AAAA",
        "tipoMovimiento, Compra, El Tipo de movimiento Compra no es válido",
        "tipoMovimiento, ingreso, El Tipo de movimiento ingreso no es válido"
    })
    void deberia_rechazar_filtros_invalidos(String parametro, String valor, String mensajeEsperado) {
        verificarError(get(RUTA + "?" + parametro + "={v}", CON_MOVIMIENTOS, valor), 400, mensajeEsperado);
    }

    @Test
    void deberia_rechazar_una_fecha_desde_posterior_a_la_fecha_hasta() {
        verificarError(get(RUTA + "?fechaDesde={d}&fechaHasta={h}", CON_MOVIMIENTOS, "02/12/2026", "01/12/2026"),
                400, "La Fecha desde no puede ser posterior a la Fecha hasta");
    }

    private void insertarArticulo(String codigo, String nombre) {
        jdbc.update("""
                INSERT INTO articulo (codigo, nombre, tipo, existencias, umbral_minimo, unidad_medida)
                VALUES (?, ?, 'MATERIA_PRIMA', 0, 0, 'kg')
                """, codigo, nombre);
    }

    private void insertarMovimiento(String codigo, String tipo, String origen, String cantidad, LocalDate fecha,
            String referencia, String proveedor, String costo, String registro) {
        Long articuloId = jdbc.queryForObject("SELECT id FROM articulo WHERE codigo = ?", Long.class, codigo);
        jdbc.update("""
                INSERT INTO movimiento (articulo_id, tipo, origen, cantidad, fecha, referencia, proveedor,
                                        costo_unitario, solicitud_id, fecha_registro)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, articuloId, tipo, origen, new BigDecimal(cantidad), fecha, referencia, proveedor,
                costo == null ? null : new BigDecimal(costo), UUID.randomUUID(),
                Timestamp.from(Instant.parse(registro)));
    }

    private RestClient cliente() {
        return RestClient.create("http://localhost:" + puerto);
    }

    private Respuesta get(String plantilla, Object... parametros) {
        return cliente().get().uri(plantilla, parametros)
                .exchange((peticion, respuesta) -> new Respuesta(respuesta.getStatusCode().value(),
                        new String(respuesta.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    }

    private HistorialMovimientosDto consultar(Respuesta respuesta) {
        assertThat(respuesta.estado()).as("Respuesta HTTP: %s", respuesta.cuerpo()).isEqualTo(200);
        return json.readValue(respuesta.cuerpo(), HistorialMovimientosDto.class);
    }

    private void verificarError(Respuesta respuesta, int estadoEsperado, String mensajeEsperado) {
        assertThat(respuesta.estado()).as("Respuesta HTTP: %s", respuesta.cuerpo()).isEqualTo(estadoEsperado);
        ErrorResponse error = json.readValue(respuesta.cuerpo(), ErrorResponse.class);
        assertThat(error.codigo()).isEqualTo(estadoEsperado);
        assertThat(error.mensaje()).isEqualTo(mensajeEsperado);
    }

    private static void verificarReferencias(HistorialMovimientosDto historial, String... referencias) {
        assertThat(historial.movimientos()).extracting(MovimientoHistorialDto::referencia)
                .containsExactly(referencias);
    }

    private static void verificarVacio(HistorialMovimientosDto historial, String codigo, String nombre) {
        assertThat(historial.codigo()).isEqualTo(codigo);
        assertThat(historial.nombre()).isEqualTo(nombre);
        assertThat(historial.mensaje()).isEqualTo(
                "No se encontraron movimientos para el artículo %s con los filtros indicados".formatted(codigo));
        assertThat(historial.movimientos()).isEmpty();
        assertThat(historial.pagina()).isEqualTo(1);
        assertThat(historial.totalPaginas()).isZero();
    }

    private static void verificarFila(MovimientoHistorialDto fila, String fecha, String tipo, String origen,
            String cantidad, String proveedor, String costo) {
        assertThat(fila.fecha()).isEqualTo(fecha);
        assertThat(fila.tipo()).isEqualTo(tipo);
        assertThat(fila.origen()).isEqualTo(origen);
        assertThat(fila.cantidad()).isEqualByComparingTo(cantidad);
        assertThat(fila.proveedor()).isEqualTo(proveedor);
        if (costo == null) {
            assertThat(fila.costoUnitario()).isNull();
        } else {
            assertThat(fila.costoUnitario()).isEqualByComparingTo(costo);
        }
    }

    private record Respuesta(int estado, String cuerpo) {
    }
}
