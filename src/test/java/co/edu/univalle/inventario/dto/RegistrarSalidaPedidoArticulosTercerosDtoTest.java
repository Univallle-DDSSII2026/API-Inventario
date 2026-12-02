package co.edu.univalle.inventario.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class RegistrarSalidaPedidoArticulosTercerosDtoTest {

    @Test
    void deberia_conservar_cantidad_exacta_y_posiciones_para_validacion_por_linea() {
        var dto = JsonMapper.builder().build().readValue("""
                {"referenciaPedido":"PED","fecha":"02/12/2026","lineas":[
                    {"codigo":"AT-00001","cantidad":9007199254740993},
                    null,
                    {"codigo":"AT-00002","cantidad":{"valor":2}},
                    {"codigo":"AT-00003","cantidad":1.0}
                ]}
                """, RegistrarSalidaPedidoArticulosTercerosDto.class);

        assertThat(dto.referenciaPedido()).isEqualTo("PED");
        assertThat(dto.fecha()).isEqualTo("02/12/2026");
        assertThat(dto.lineas()).hasSize(4);
        assertThat(dto.lineas().get(0).codigo()).isEqualTo("AT-00001");
        assertThat(dto.lineas().get(0).cantidad()).isEqualTo("9007199254740993");
        assertThat(dto.lineas().get(1)).isNull();
        assertThat(dto.lineas().get(2).cantidad()).isEqualTo("no numérico");
        assertThat(dto.lineas().get(3).cantidad()).isEqualTo("1.0");
    }
}
