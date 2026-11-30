package co.edu.univalle.inventario.config;

import co.edu.univalle.inventario.seguridad.ApiKeyFilter;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Contrato OpenAPI de la API: lo publica Swagger UI (Utility Layer).
 */
@Configuration
public class OpenApiConfig {

    private static final String ESQUEMA_API_KEY = "ApiKey";

    @Bean
    OpenAPI documentacion() {
        return new OpenAPI()
                .info(new Info().title("API de Inventario (Equipo 4)").version("0.1.0"))
                .components(new Components().addSecuritySchemes(ESQUEMA_API_KEY, new SecurityScheme()
                        .type(SecurityScheme.Type.APIKEY)
                        .in(SecurityScheme.In.HEADER)
                        .name(ApiKeyFilter.CABECERA)
                        .description("Llave entregada a cada consumidor. Si la API no tiene llaves configuradas "
                                + "(local), no hace falta.")))
                .addSecurityItem(new SecurityRequirement().addList(ESQUEMA_API_KEY));
    }
}
