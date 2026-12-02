package co.edu.univalle.inventario.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class RegistrarSalidaPedidoDtoTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void deberia_conservar_enteros_grandes_y_valores_crudos_en_las_lineas() {
        String cuerpo = """
                {
                  "referenciaPedido": "PED-2026-001",
                  "fecha": "01/12/2026",
                  "lineas": [
                    { "codigo": "PT-00001", "cantidad": 99999999999999999999999999 },
                    { "codigo": "PT-00002", "cantidad": "12" }
                  ]
                }
                """;

        RegistrarSalidaPedidoDto dto = json.readValue(cuerpo, RegistrarSalidaPedidoDto.class);

        assertThat(dto.referenciaPedido()).isEqualTo("PED-2026-001");
        assertThat(dto.fecha()).isEqualTo("01/12/2026");
        assertThat(dto.lineas()).hasSize(2);
        assertThat(dto.lineas().get(0).codigo()).isEqualTo("PT-00001");
        assertThat(dto.lineas().get(0).cantidad()).isEqualTo("99999999999999999999999999");
        assertThat(dto.lineas().get(1).cantidad()).isEqualTo("12");
    }

    @Test
    void deberia_convertir_cantidad_no_escalar_en_texto_no_numerico() {
        String cuerpo = """
                {
                  "referenciaPedido": "PED-2026-002",
                  "fecha": "01/12/2026",
                  "lineas": [
                    { "codigo": "PT-00001", "cantidad": true },
                    { "codigo": "PT-00002", "cantidad": { "valor": 3 } },
                    { "codigo": "PT-00003", "cantidad": [1, 2] }
                  ]
                }
                """;

        RegistrarSalidaPedidoDto dto = json.readValue(cuerpo, RegistrarSalidaPedidoDto.class);

        assertThat(dto.lineas())
                .extracting(LineaSalidaPedidoDto::cantidad)
                .containsExactly("no numérico", "no numérico", "no numérico");
    }
}
