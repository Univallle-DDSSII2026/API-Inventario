package co.edu.univalle.inventario.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class RegistrarSalidaFabricacionDtoTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void deberia_conservar_los_digitos_de_las_cantidades_y_los_valores_crudos() {
        String cuerpo = """
                {
                  "referenciaFabricacion": "OF-2026-001",
                  "fecha": "01/12/2026",
                  "lineas": [
                    { "codigo": "MP-00001", "cantidad": 12.50 },
                    { "codigo": "AT-00001", "cantidad": "3" }
                  ]
                }
                """;

        RegistrarSalidaFabricacionDto dto = json.readValue(cuerpo, RegistrarSalidaFabricacionDto.class);

        assertThat(dto.referenciaFabricacion()).isEqualTo("OF-2026-001");
        assertThat(dto.fecha()).isEqualTo("01/12/2026");
        assertThat(dto.lineas()).hasSize(2);
        assertThat(dto.lineas().get(0).codigo()).isEqualTo("MP-00001");
        assertThat(dto.lineas().get(0).cantidad()).isEqualTo("12.50");
        assertThat(dto.lineas().get(1).cantidad()).isEqualTo("3");
    }

    @Test
    void deberia_convertir_cantidad_no_escalar_en_texto_no_numerico() {
        String cuerpo = """
                {
                  "referenciaFabricacion": "OF-2026-002",
                  "fecha": "01/12/2026",
                  "lineas": [
                    { "codigo": "MP-00001", "cantidad": true },
                    { "codigo": "AT-00001", "cantidad": { "valor": 3 } },
                    { "codigo": "AT-00002", "cantidad": [1, 2] }
                  ]
                }
                """;

        RegistrarSalidaFabricacionDto dto = json.readValue(cuerpo, RegistrarSalidaFabricacionDto.class);

        assertThat(dto.lineas())
                .extracting(LineaSalidaFabricacionDto::cantidad)
                .containsExactly("no numérico", "no numérico", "no numérico");
    }
}