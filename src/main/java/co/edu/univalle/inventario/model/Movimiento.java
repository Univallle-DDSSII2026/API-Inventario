package co.edu.univalle.inventario.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Movimiento de inventario almacenado en la tabla definida por Flyway. */
@Entity
@Table(name = "movimiento")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Movimiento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "articulo_id", nullable = false)
    private Articulo articulo;

    @Column(nullable = false, length = 10)
    private String tipo;

    @Column(nullable = false, length = 12)
    private String origen;

    @Column(nullable = false, columnDefinition = "numeric")
    private BigDecimal cantidad;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(nullable = false, length = 30)
    private String referencia;

    @Column(length = 100)
    private String proveedor;

    @Column(name = "costo_unitario", columnDefinition = "numeric")
    private BigDecimal costoUnitario;

    @Column(name = "solicitud_id", nullable = false)
    private UUID solicitudId;

    @Column(name = "fecha_registro", nullable = false)
    private Instant fechaRegistro;

    /**
     * Crea un ingreso de fabricación con su propio identificador de solicitud.
     * @param articulo producto terminado que recibe el ingreso
     * @param cantidad unidades fabricadas
     * @param fecha fecha de fabricación
     * @param referencia referencia de fabricación
     * @return movimiento listo para persistir
     */
    public static Movimiento ingresoFabricacion(Articulo articulo, BigDecimal cantidad, LocalDate fecha,
            String referencia) {
        Movimiento movimiento = new Movimiento();
        movimiento.articulo = articulo;
        movimiento.tipo = "Ingreso";
        movimiento.origen = "Fabricación";
        movimiento.cantidad = cantidad;
        movimiento.fecha = fecha;
        movimiento.referencia = referencia;
        movimiento.solicitudId = UUID.randomUUID();
        movimiento.fechaRegistro = Instant.now();
        return movimiento;
    }

    /**
     * Crea un ingreso por compra de artículo de terceros con su propio identificador de solicitud (HU_CUTIT_13).
     * @param articulo artículo de terceros que recibe el ingreso
     * @param cantidad unidades compradas
     * @param fecha fecha de la compra
     * @param referencia número de factura u orden de compra
     * @param proveedor nombre del proveedor
     * @param costoUnitario costo unitario en COP
     * @return movimiento listo para persistir
     */
    public static Movimiento ingresoCompra(Articulo articulo, BigDecimal cantidad, LocalDate fecha,
            String referencia, String proveedor, BigDecimal costoUnitario) {
        Movimiento movimiento = new Movimiento();
        movimiento.articulo = articulo;
        movimiento.tipo = "Ingreso";
        movimiento.origen = "Compra";
        movimiento.cantidad = cantidad;
        movimiento.fecha = fecha;
        movimiento.referencia = referencia;
        movimiento.proveedor = proveedor;
        movimiento.costoUnitario = costoUnitario;
        movimiento.solicitudId = UUID.randomUUID();
        movimiento.fechaRegistro = Instant.now();
        return movimiento;
    }

    /**
     * Crea una salida por pedido de producto terminado asociada a una solicitud (HU_CUTIT_04).
     * @param articulo producto terminado que sale del inventario
     * @param cantidad unidades entregadas en el pedido
     * @param fecha fecha de la salida
     * @param referencia referencia del pedido o backorder
     * @param solicitudId identificador compartido por todas las líneas de la misma solicitud
     * @return movimiento listo para persistir
     */
    public static Movimiento salidaPedido(Articulo articulo, BigDecimal cantidad, LocalDate fecha,
            String referencia, UUID solicitudId) {
        Movimiento movimiento = new Movimiento();
        movimiento.articulo = articulo;
        movimiento.tipo = "Salida";
        movimiento.origen = "Pedido";
        movimiento.cantidad = cantidad;
        movimiento.fecha = fecha;
        movimiento.referencia = referencia;
        movimiento.solicitudId = solicitudId;
        movimiento.fechaRegistro = Instant.now();
        return movimiento;
    }

        /**
     * Crea una salida de insumos por fabricación de una materia prima o un artículo de terceros (HU_CUTIT_12).
     * Es igual a una salida por pedido, pero con origen "Fabricación".
     * @param articulo materia prima o artículo de terceros que sale del inventario
     * @param cantidad cantidad consumida en la fabricación
     * @param fecha fecha de la salida
     * @param referencia referencia de fabricación
     * @param solicitudId identificador compartido por todas las líneas de la misma solicitud
     * @return movimiento listo para persistir
     */
    public static Movimiento salidaFabricacion(Articulo articulo, BigDecimal cantidad, LocalDate fecha,
            String referencia, UUID solicitudId) {
        Movimiento movimiento = salidaPedido(articulo, cantidad, fecha, referencia, solicitudId);
        movimiento.origen = "Fabricación";
        return movimiento;
    }
}
