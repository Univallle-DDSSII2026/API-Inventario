package co.edu.univalle.inventario.dto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class RegistrarIngresoCompraMateriasPrimasDtoTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    void deberia_conservar_los_digitos_de_cantidad_y_costo_unitario() {
        var dto = json.readValue("""
                {"codigo":"MP-00001","cantidad":12.50,"fecha":"24/11/2026",
                "numeroFactura":"FAC-001","proveedor":"Aceros del Valle S.A.",
                "costoUnitario":8500.50}
                """, RegistrarIngresoCompraMateriasPrimasDto.class);
        assertThat(dto.codigo()).isEqualTo("MP-00001");
        assertThat(dto.cantidad()).isEqualTo("12.50");
        assertThat(dto.fecha()).isEqualTo("24/11/2026");
        assertThat(dto.numeroFactura()).isEqualTo("FAC-001");
        assertThat(dto.proveedor()).isEqualTo("Aceros del Valle S.A.");
        assertThat(dto.costoUnitario()).isEqualTo("8500.50");
    }

    @Test
    void deberia_distinguir_campos_vacios_de_valores_no_numericos() {
        var ausente = json.readValue("{}", RegistrarIngresoCompraMateriasPrimasDto.class);
        var nulos = json.readValue("{\"cantidad\":null,\"costoUnitario\":null}",
                RegistrarIngresoCompraMateriasPrimasDto.class);
        var vacios = json.readValue("{\"cantidad\":\" \",\"costoUnitario\":\" \"}",
                RegistrarIngresoCompraMateriasPrimasDto.class);
        var invalidos = json.readValue("""
                {"cantidad":[1,2],"costoUnitario":{"valor":100}}
                """, RegistrarIngresoCompraMateriasPrimasDto.class);

        assertThat(ausente.cantidad()).isNull();
        assertThat(ausente.costoUnitario()).isNull();
        assertThat(nulos.cantidad()).isNull();
        assertThat(nulos.costoUnitario()).isNull();
        assertThat(vacios.cantidad()).isEqualTo(" ");
        assertThat(vacios.costoUnitario()).isEqualTo(" ");
        assertThat(invalidos.cantidad()).isNotBlank();
        assertThat(invalidos.costoUnitario()).isNotBlank();
    }
}
