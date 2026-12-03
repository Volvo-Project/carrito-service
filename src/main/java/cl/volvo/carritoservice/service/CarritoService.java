package cl.volvo.carritoservice.service;

import cl.volvo.carritoservice.client.ProductoClient;
import cl.volvo.carritoservice.dto.ActualizarCantidadRequestDTO;
import cl.volvo.carritoservice.dto.AgregarItemRequestDTO;
import cl.volvo.carritoservice.dto.CarritoResponseDTO;
import cl.volvo.carritoservice.dto.ItemCarritoResponseDTO;
import cl.volvo.carritoservice.dto.OrdenResponseDTO;
import cl.volvo.carritoservice.dto.ProductoDTO;
import cl.volvo.carritoservice.dto.UsuarioTokenDTO;
import cl.volvo.carritoservice.exception.CarritoVacioException;
import cl.volvo.carritoservice.exception.RecursoNoEncontradoException;
import cl.volvo.carritoservice.exception.StockInsuficienteException;
import cl.volvo.carritoservice.model.Carrito;
import cl.volvo.carritoservice.model.ItemCarrito;
import cl.volvo.carritoservice.repository.CarritoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Slf4j
@Service
@RequiredArgsConstructor
public class CarritoService {

    private final CarritoRepository carritoRepo;
    private final ProductoClient productoClient;
    private final OrdenService ordenService;

    // ===================== MÉTODOS PÚBLICOS (los usa el controller) =====================

    @Transactional
    public CarritoResponseDTO obtenerCarrito(Long usuarioId) {
        return toDto(buscarOCrear(usuarioId));
    }

    @Transactional
    public CarritoResponseDTO agregarItem(Long usuarioId, AgregarItemRequestDTO dto) {
        // 1) Le pregunto a producto-service si el producto existe (si no, lanza 404)
        ProductoDTO producto = productoClient.obtenerProducto(dto.getProductoId());

        Carrito carrito = buscarOCrear(usuarioId);
        Optional<ItemCarrito> existente = buscarItem(carrito, dto.getProductoId());

        // 2) Si ya estaba en el carrito, se suma la cantidad nueva a la que ya tenía
        int cantidadActual = existente.map(ItemCarrito::getCantidad).orElse(0);
        int cantidadFinal = cantidadActual + dto.getCantidad();

        // 3) Valido el stock contra la cantidad TOTAL, no solo contra la que se agrega
        validarStock(producto, cantidadFinal);

        if (existente.isPresent()) {
            ItemCarrito item = existente.get();
            item.setCantidad(cantidadFinal);
            item.setNombreProducto(producto.getNombre());   // refresco la "foto" del producto
            item.setPrecioUnitario(producto.getPrecio());
        } else {
            ItemCarrito item = new ItemCarrito();
            item.setCarrito(carrito);                        // lado dueño de la relación (@JoinColumn)
            item.setProductoId(producto.getId());
            item.setNombreProducto(producto.getNombre());
            item.setPrecioUnitario(producto.getPrecio());
            item.setCantidad(cantidadFinal);
            carrito.getItems().add(item);                    // cascade = ALL lo guarda junto al carrito
        }

        log.info("USUARIO {} AGREGÓ {} x PRODUCTO {}", usuarioId, dto.getCantidad(), producto.getId());
        return guardar(carrito);
    }

    @Transactional
    public CarritoResponseDTO actualizarCantidad(Long usuarioId, Long productoId, ActualizarCantidadRequestDTO dto) {
        Carrito carrito = buscarOCrear(usuarioId);
        ItemCarrito item = buscarItem(carrito, productoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Producto en el carrito", productoId));

        // El stock pudo cambiar desde que se agregó: se vuelve a validar
        ProductoDTO producto = productoClient.obtenerProducto(productoId);
        validarStock(producto, dto.getCantidad());

        item.setCantidad(dto.getCantidad());
        item.setPrecioUnitario(producto.getPrecio());

        log.info("USUARIO {} CAMBIÓ PRODUCTO {} A CANTIDAD {}", usuarioId, productoId, dto.getCantidad());
        return guardar(carrito);
    }

    @Transactional
    public CarritoResponseDTO eliminarItem(Long usuarioId, Long productoId) {
        Carrito carrito = buscarOCrear(usuarioId);

        // removeIf devuelve true si encontró y sacó algo.
        // Al sacarlo de la lista, orphanRemoval = true lo borra de la base de datos.
        boolean eliminado = carrito.getItems().removeIf(item -> item.getProductoId().equals(productoId));
        if (!eliminado) {
            throw new RecursoNoEncontradoException("Producto en el carrito", productoId);
        }

        log.info("USUARIO {} ELIMINÓ PRODUCTO {} DEL CARRITO", usuarioId, productoId);
        return guardar(carrito);
    }

    @Transactional
    public CarritoResponseDTO vaciar(Long usuarioId) {
        Carrito carrito = buscarOCrear(usuarioId);
        carrito.getItems().clear();   // orphanRemoval borra todos los items
        log.info("USUARIO {} VACIÓ SU CARRITO", usuarioId);
        return guardar(carrito);
    }

    /**
     * Confirma la compra: revalida stock de TODOS los items, descuenta el stock en
     * producto-service, guarda la orden (boleta) y deja el carrito vacío. Devuelve la orden creada.
     *
     * @param authorization header "Bearer xxx" del usuario; producto-service lo exige
     *                      para descontar stock (rol ADMIN o CLIENTE).
     * @param usuario       correo y nombre del JWT, se guardan en la orden para el vendedor.
     */
    @Transactional
    public OrdenResponseDTO confirmar(Long usuarioId, String authorization, UsuarioTokenDTO usuario) {
        Carrito carrito = buscarOCrear(usuarioId);
        if (carrito.getItems().isEmpty()) {
            throw new CarritoVacioException();
        }

        // 1) Primero valido TODO. Si un solo producto falla, no se descuenta nada.
        for (ItemCarrito item : carrito.getItems()) {
            ProductoDTO producto = productoClient.obtenerProducto(item.getProductoId());
            validarStock(producto, item.getCantidad());
        }

        // 2) Recién ahora descuento, producto por producto
        for (ItemCarrito item : carrito.getItems()) {
            productoClient.descontarStock(item.getProductoId(), item.getCantidad(), authorization);
        }

        // 3) Guardo la orden (boleta) ANTES de vaciar, y luego vacío el carrito
        OrdenResponseDTO orden = ordenService.crearDesdeCarrito(carrito, usuario);
        carrito.getItems().clear();
        guardar(carrito);

        log.info("USUARIO {} CONFIRMÓ COMPRA: ORDEN {}, {} ITEMS, TOTAL {}",
                usuarioId, orden.getId(), orden.getTotalItems(), orden.getTotal());
        return orden;
    }

    // ===================== MÉTODOS PRIVADOS (ayudantes) =====================

    private Carrito buscarOCrear(Long usuarioId) {
        return carritoRepo.findByUsuarioId(usuarioId)
                .orElseGet(() -> {
                    Carrito nuevo = new Carrito();
                    nuevo.setUsuarioId(usuarioId);
                    nuevo.setFechaActualizacion(LocalDateTime.now());
                    log.info("CARRITO CREADO PARA USUARIO {}", usuarioId);
                    return carritoRepo.save(nuevo);
                });
    }

    private Optional<ItemCarrito> buscarItem(Carrito carrito, Long productoId) {
        return carrito.getItems().stream()
                .filter(item -> item.getProductoId().equals(productoId))
                .findFirst();
    }

    private void validarStock(ProductoDTO producto, int cantidadSolicitada) {
        int disponible = producto.getStock() == null ? 0 : producto.getStock();
        if (cantidadSolicitada > disponible) {
            throw new StockInsuficienteException(producto.getNombre(), disponible, cantidadSolicitada);
        }
    }

    private CarritoResponseDTO guardar(Carrito carrito) {
        carrito.setFechaActualizacion(LocalDateTime.now());
        return toDto(carritoRepo.save(carrito));
    }

    private CarritoResponseDTO toDto(Carrito carrito) {
        List<ItemCarritoResponseDTO> items = carrito.getItems().stream()
                .map(item -> new ItemCarritoResponseDTO(
                        item.getProductoId(),
                        item.getNombreProducto(),
                        item.getPrecioUnitario(),
                        item.getCantidad(),
                        item.getPrecioUnitario() * item.getCantidad()
                ))
                .toList();

        int totalItems = items.stream().mapToInt(ItemCarritoResponseDTO::getCantidad).sum();
        int total = items.stream().mapToInt(ItemCarritoResponseDTO::getSubtotal).sum();

        return new CarritoResponseDTO(
                carrito.getId(),
                carrito.getUsuarioId(),
                items,
                totalItems,
                total,
                carrito.getFechaActualizacion()
        );
    }
}
