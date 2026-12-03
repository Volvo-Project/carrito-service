package cl.volvo.carritoservice.service;

import cl.volvo.carritoservice.dto.DetalleOrdenResponseDTO;
import cl.volvo.carritoservice.dto.OrdenResponseDTO;
import cl.volvo.carritoservice.dto.UsuarioTokenDTO;
import cl.volvo.carritoservice.exception.RecursoNoEncontradoException;
import cl.volvo.carritoservice.model.Carrito;
import cl.volvo.carritoservice.model.DetalleOrden;
import cl.volvo.carritoservice.model.Orden;
import cl.volvo.carritoservice.repository.OrdenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrdenService {

    private final OrdenRepository ordenRepo;

    /**
     * Crea la orden (boleta) con lo que hay en el carrito. La llama CarritoService.confirmar
     * después de descontar el stock y ANTES de vaciar el carrito.
     */
    @Transactional
    public OrdenResponseDTO crearDesdeCarrito(Carrito carrito, UsuarioTokenDTO usuario) {
        Orden orden = new Orden();
        orden.setUsuarioId(carrito.getUsuarioId());
        orden.setCorreoUsuario(usuario != null ? usuario.correo() : null);
        orden.setNombreUsuario(usuario != null ? usuario.nombre() : null);
        orden.setFecha(LocalDateTime.now());

        carrito.getItems().forEach(item -> {
            DetalleOrden detalle = new DetalleOrden();
            detalle.setOrden(orden);
            detalle.setProductoId(item.getProductoId());
            detalle.setNombreProducto(item.getNombreProducto());
            detalle.setPrecioUnitario(item.getPrecioUnitario());
            detalle.setCantidad(item.getCantidad());
            detalle.setSubtotal(item.getPrecioUnitario() * item.getCantidad());
            orden.getDetalles().add(detalle);
        });

        orden.setTotalItems(orden.getDetalles().stream().mapToInt(DetalleOrden::getCantidad).sum());
        orden.setTotal(orden.getDetalles().stream().mapToInt(DetalleOrden::getSubtotal).sum());

        Orden guardada = ordenRepo.save(orden);
        log.info("ORDEN {} CREADA PARA USUARIO {}: {} ITEMS, TOTAL {}",
                guardada.getId(), guardada.getUsuarioId(), guardada.getTotalItems(), guardada.getTotal());
        return toDto(guardada);
    }

    /** Vista del vendedor (y admin): todas las órdenes, la más reciente primero. */
    @Transactional(readOnly = true)
    public List<OrdenResponseDTO> listarTodas() {
        return ordenRepo.findAllByOrderByFechaDesc().stream().map(this::toDto).toList();
    }

    /** "Mis compras": solo las órdenes del usuario del token. */
    @Transactional(readOnly = true)
    public List<OrdenResponseDTO> listarDeUsuario(Long usuarioId) {
        return ordenRepo.findByUsuarioIdOrderByFechaDesc(usuarioId).stream().map(this::toDto).toList();
    }

    /**
     * Detalle de una orden. El vendedor y el admin ven cualquiera;
     * un cliente solo puede ver las suyas (si pide otra, 403).
     */
    @Transactional(readOnly = true)
    public OrdenResponseDTO obtener(Long ordenId, Long usuarioId, boolean puedeVerTodas) {
        Orden orden = ordenRepo.findById(ordenId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Orden", ordenId));
        if (!puedeVerTodas && !orden.getUsuarioId().equals(usuarioId)) {
            log.warn("USUARIO {} INTENTÓ VER LA ORDEN {} DE OTRO USUARIO", usuarioId, ordenId);
            throw new AccessDeniedException("LA ORDEN NO PERTENECE AL USUARIO");
        }
        return toDto(orden);
    }

    private OrdenResponseDTO toDto(Orden orden) {
        List<DetalleOrdenResponseDTO> detalles = orden.getDetalles().stream()
                .map(d -> new DetalleOrdenResponseDTO(
                        d.getProductoId(), d.getNombreProducto(), d.getPrecioUnitario(), d.getCantidad(), d.getSubtotal()))
                .toList();
        return new OrdenResponseDTO(
                orden.getId(),
                orden.getUsuarioId(),
                orden.getCorreoUsuario(),
                orden.getNombreUsuario(),
                orden.getFecha(),
                orden.getTotalItems(),
                orden.getTotal(),
                detalles
        );
    }
}
