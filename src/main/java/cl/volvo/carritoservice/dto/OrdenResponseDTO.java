package cl.volvo.carritoservice.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrdenResponseDTO {

    private Long id;
    private Long usuarioId;
    private String correoUsuario;
    private String nombreUsuario;
    private LocalDateTime fecha;
    private Integer totalItems;
    private Integer total;
    private List<DetalleOrdenResponseDTO> detalles;
}
