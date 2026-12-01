package co.edu.univalle.inventario.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.client.RestClient;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * API Key y límite de peticiones de punta a punta: con llaves configuradas, el filtro protege los endpoints de negocio
 * y deja públicos la salud y Swagger. Los demás IT no definen API_KEYS, por eso corren sin autenticación.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "seguridad.api-keys=fabricacion:llave-fab,materiales:llave-mat,limitado:llave-lim",
    "seguridad.limite-por-minuto=5"
})
@ActiveProfiles("it")
class SeguridadIT {

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(DockerImageName.parse("postgres:17.9-alpine"));

    static {
        POSTGRES.start();
    }

    @Value("${local.server.port}")
    private int puerto;

    private record Respuesta(int estado, String cuerpo, String retryAfter) {
    }

    private Respuesta consultar(String ruta, String llave) {
        RestClient.RequestHeadersSpec<?> peticion = RestClient.create("http://localhost:" + puerto).get().uri(ruta);
        if (llave != null) {
            peticion = peticion.header("X-API-Key", llave);
        }
        return peticion.exchange((solicitud, respuesta) -> new Respuesta(respuesta.getStatusCode().value(),
                new String(respuesta.getBody().readAllBytes(), StandardCharsets.UTF_8),
                respuesta.getHeaders().getFirst("Retry-After")));
    }

    @Test
    void deberia_responder_401_sin_llave_y_con_llave_invalida() {
        // Act
        Respuesta sinLlave = consultar("/inventario/articulos/PT-00001", null);
        Respuesta invalida = consultar("/inventario/articulos/PT-00001", "no-es-una-llave");

        // Assert
        assertThat(sinLlave.estado()).isEqualTo(401);
        assertThat(sinLlave.cuerpo()).isEqualTo("{\"codigo\":401,\"mensaje\":\"API Key ausente o inválida\"}");
        assertThat(invalida.estado()).isEqualTo(401);
    }

    @Test
    void deberia_atender_la_peticion_con_la_llave_de_cada_consumidor() {
        // Act
        Respuesta fabricacion = consultar("/inventario/articulos/PT-00001", "llave-fab");
        Respuesta materiales = consultar("/inventario/articulos/PT-00001", "llave-mat");

        // Assert
        assertThat(fabricacion.estado()).isEqualTo(200);
        assertThat(fabricacion.cuerpo()).contains("PT-00001");
        assertThat(materiales.estado()).isEqualTo(200);
    }

    @Test
    void deberia_mantener_publicos_la_salud_y_el_contrato_openapi() {
        // Act
        Respuesta salud = consultar("/actuator/health", null);
        Respuesta contrato = consultar("/v3/api-docs", null);

        // Assert
        assertThat(salud.estado()).isEqualTo(200);
        assertThat(contrato.estado()).isEqualTo(200);
        assertThat(contrato.cuerpo()).contains("X-API-Key");
    }

    @Test
    void deberia_responder_429_al_superar_el_limite_de_un_consumidor() {
        // Act
        for (int i = 0; i < 5; i++) {
            assertThat(consultar("/inventario/articulos/PT-00001", "llave-lim").estado()).isEqualTo(200);
        }
        Respuesta excedida = consultar("/inventario/articulos/PT-00001", "llave-lim");

        // Assert
        assertThat(excedida.estado()).isEqualTo(429);
        assertThat(excedida.retryAfter()).isNotNull();
        assertThat(excedida.cuerpo())
                .isEqualTo("{\"codigo\":429,\"mensaje\":\"Superó el límite de peticiones por minuto\"}");
    }
}
