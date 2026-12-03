package cl.volvo.carritoservice.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * La "boleta" del modelo del Anexo 1 (USUARIO -> BOLETA -> DETALLE_BOLETA).
 * Se crea al confirmar la compra y NO se modifica después: es un registro histórico.
 * Por eso aquí SÍ se guardan el total y los subtotales (en el carrito se calculan),
 * y también el correo y nombre del cliente tal como venían en el JWT.
 */
@Entity
@Table(name = "ordenes")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Orden {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long usuarioId;

    @Column(length = 120)
    private String correoUsuario;

    @Column(length = 100)
    private String nombreUsuario;

    @Column(nullable = false)
    private LocalDateTime fecha;

    @Column(nullable = false)
    private Integer totalItems;

    @Column(nullable = false)
    private Integer total;

    @OneToMany(mappedBy = "orden", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<DetalleOrden> detalles = new ArrayList<>();
}
