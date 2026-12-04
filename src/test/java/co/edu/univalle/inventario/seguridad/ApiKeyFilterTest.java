package co.edu.univalle.inventario.seguridad;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ApiKeyFilterTest {

    private static final String LLAVES = "fabricacion:llave-fab-123,materiales:llave-mat-456";

    private static final List<String> RUTAS_PUBLICAS = List.of(
        "/actuator/health",
        "/swagger-ui.html",
        "/swagger-ui/index.html",
        "/v3/api-docs",
        "/v3/api-docs/swagger-config",
        "/webhooks/notificaciones");

    private ApiKeyFilter filtro(String llaves, int limite) {
        return new ApiKeyFilter(new SeguridadProperties(llaves, limite), Clock.systemUTC());
    }

    private record Resultado(MockHttpServletResponse respuesta, MockFilterChain cadena) {
        boolean paso() {
            return cadena.getRequest() != null;
        }

        String cuerpo() throws Exception {
            return respuesta.getContentAsString(StandardCharsets.UTF_8);
        }
    }

    private Resultado enviar(ApiKeyFilter filtro, String ruta, String llave) throws Exception {
        MockHttpServletRequest peticion = new MockHttpServletRequest("GET", ruta);
        if (llave != null) {
            peticion.addHeader(ApiKeyFilter.CABECERA, llave);
        }
        MockHttpServletResponse respuesta = new MockHttpServletResponse();
        MockFilterChain cadena = new MockFilterChain();
        filtro.doFilter(peticion, respuesta, cadena);
        return new Resultado(respuesta, cadena);
    }

    @Test
    void deberia_dejar_pasar_todo_cuando_no_hay_llaves_configuradas() throws Exception {
        // Arrange
        ApiKeyFilter filtro = filtro("", 1);

        // Act
        Resultado primera = enviar(filtro, "/inventario/articulos/PT-00001", null);
        Resultado segunda = enviar(filtro, "/inventario/articulos/PT-00001", null);

        // Assert
        assertThat(primera.paso()).isTrue();
        assertThat(segunda.paso()).isTrue();
    }

    @Test
    void deberia_responder_401_sin_llave() throws Exception {
        // Act
        Resultado resultado = enviar(filtro(LLAVES, 60), "/inventario/articulos/PT-00001", null);

        // Assert
        assertThat(resultado.paso()).isFalse();
        assertThat(resultado.respuesta().getStatus()).isEqualTo(401);
        assertThat(resultado.respuesta().getContentType()).startsWith("application/json");
        assertThat(resultado.cuerpo()).isEqualTo("{\"codigo\":401,\"mensaje\":\"API Key ausente o inválida\"}");
    }

    @Test
    void deberia_responder_401_con_llave_en_blanco() throws Exception {
        // Act
        Resultado resultado = enviar(filtro(LLAVES, 60), "/inventario/articulos/PT-00001", "  ");

        // Assert
        assertThat(resultado.respuesta().getStatus()).isEqualTo(401);
    }

    @Test
    void deberia_responder_401_con_llave_invalida() throws Exception {
        // Act
        Resultado resultado = enviar(filtro(LLAVES, 60), "/inventario/articulos/PT-00001", "otra-llave");

        // Assert
        assertThat(resultado.paso()).isFalse();
        assertThat(resultado.respuesta().getStatus()).isEqualTo(401);
    }

    @Test
    void deberia_dejar_pasar_con_la_llave_de_cualquier_consumidor() throws Exception {
        // Arrange
        ApiKeyFilter filtro = filtro(LLAVES, 60);

        // Act
        Resultado fabricacion = enviar(filtro, "/inventario/articulos/PT-00001", "llave-fab-123");
        Resultado materiales = enviar(filtro, "/inventario/articulos/PT-00001", "llave-mat-456");

        // Assert
        assertThat(fabricacion.paso()).isTrue();
        assertThat(materiales.paso()).isTrue();
    }

    @Test
    void deberia_responder_429_con_retry_after_al_superar_el_limite() throws Exception {
        // Arrange
        ApiKeyFilter filtro = filtro(LLAVES, 2);
        enviar(filtro, "/inventario/articulos/PT-00001", "llave-fab-123");
        enviar(filtro, "/inventario/articulos/PT-00001", "llave-fab-123");

        // Act
        Resultado resultado = enviar(filtro, "/inventario/articulos/PT-00001", "llave-fab-123");

        // Assert
        assertThat(resultado.paso()).isFalse();
        assertThat(resultado.respuesta().getStatus()).isEqualTo(429);
        assertThat(Long.parseLong(resultado.respuesta().getHeader("Retry-After"))).isBetween(1L, 60L);
        assertThat(resultado.cuerpo())
                .isEqualTo("{\"codigo\":429,\"mensaje\":\"Superó el límite de peticiones por minuto\"}");
    }

    @Test
    void deberia_limitar_a_un_consumidor_sin_afectar_al_otro() throws Exception {
        // Arrange
        ApiKeyFilter filtro = filtro(LLAVES, 1);
        enviar(filtro, "/inventario/articulos/PT-00001", "llave-fab-123");

        // Act
        Resultado fabricacion = enviar(filtro, "/inventario/articulos/PT-00001", "llave-fab-123");
        Resultado materiales = enviar(filtro, "/inventario/articulos/PT-00001", "llave-mat-456");

        // Assert
        assertThat(fabricacion.respuesta().getStatus()).isEqualTo(429);
        assertThat(materiales.paso()).isTrue();
    }

    @Test
    void deberia_mantener_publicos_la_salud_y_swagger_sin_contar_para_el_limite() throws Exception {
        // Arrange
        ApiKeyFilter filtro = filtro(LLAVES, 1);

        // Act / Assert
        for (String ruta : RUTAS_PUBLICAS) {
            assertThat(enviar(filtro, ruta, null).paso()).as(ruta).isTrue();
        }
    }

    @Test
    void deberia_exigir_llave_en_las_metricas_de_prometheus() throws Exception {
        // Arrange
        ApiKeyFilter filtro = filtro(LLAVES, 60);

        // Act
        Resultado sinLlave = enviar(filtro, "/actuator/prometheus", null);
        Resultado conLlave = enviar(filtro, "/actuator/prometheus", "llave-fab-123");

        // Assert
        assertThat(sinLlave.paso()).isFalse();
        assertThat(sinLlave.respuesta().getStatus()).isEqualTo(401);
        assertThat(conLlave.paso()).isTrue();
    }

    @Test
    void deberia_interpretar_las_llaves_por_consumidor() {
        // Act
        Map<String, String> llaves = ApiKeyFilter.interpretar(" fabricacion : abc ,materiales:def");

        // Assert
        assertThat(llaves).containsExactly(Map.entry("fabricacion", "abc"), Map.entry("materiales", "def"));
        assertThat(ApiKeyFilter.interpretar(null)).isEmpty();
        assertThat(ApiKeyFilter.interpretar("   ")).isEmpty();
    }

    @Test
    void deberia_fallar_al_arrancar_si_las_llaves_tienen_formato_invalido() {
        // Act / Assert
        for (String invalida : List.of("solo-llave", "fabricacion:", ":llave", "a:b,,c:d")) {
            assertThatThrownBy(() -> filtro(invalida, 60)).as(invalida)
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("consumidor:llave");
        }
    }
}
