package cl.volvo.carritoservice.service;

import cl.volvo.carritoservice.dto.OrdenResponseDTO;
import cl.volvo.carritoservice.dto.UsuarioTokenDTO;
import cl.volvo.carritoservice.exception.RecursoNoEncontradoException;
import cl.volvo.carritoservice.model.Carrito;
import cl.volvo.carritoservice.model.DetalleOrden;
import cl.volvo.carritoservice.model.ItemCarrito;
import cl.volvo.carritoservice.model.Orden;
import cl.volvo.carritoservice.repository.OrdenRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("PRUEBAS UNITARIAS DEL SERVICE DE ÓRDENES")
class OrdenServiceTest {

    @Mock
    private OrdenRepository ordenRepo;

    @InjectMocks
    private OrdenService ordenService;

    private Orden ordenDe(Long id, Long usuarioId) {
        Orden orden = new Orden(id, usuarioId, "u" + usuarioId + "@volvo.cl", "Usuario " + usuarioId,
                LocalDateTime.now(), 2, 2000, new ArrayList<>());
        orden.getDetalles().add(new DetalleOrden(1L, orden, 5L, "God of War", 1000, 2, 2000));
        return orden;
    }

    @Test
    @DisplayName("CREAR: COPIA LOS ITEMS DEL CARRITO, CALCULA SUBTOTALES Y TOTAL, Y GUARDA QUIÉN COMPRÓ")
    void crearDesdeCarrito() {
        Carrito carrito = new Carrito(1L, 7L, LocalDateTime.now(), new ArrayList<>());
        carrito.getItems().add(new ItemCarrito(null, carrito, 5L, "God of War", 1000, 2));
        carrito.getItems().add(new ItemCarrito(null, carrito, 6L, "Halo", 500, 3));
        when(ordenRepo.save(any(Orden.class))).thenAnswer(inv -> {
            Orden o = inv.getArgument(0);
            o.setId(10L);
            return o;
        });

        OrdenResponseDTO r = ordenService.crearDesdeCarrito(carrito, new UsuarioTokenDTO("ana@volvo.cl", "Ana"));

        assertEquals(10L, r.getId());
        assertEquals(7L, r.getUsuarioId());
        assertEquals("ana@volvo.cl", r.getCorreoUsuario());
        assertEquals("Ana", r.getNombreUsuario());
        assertEquals(5, r.getTotalItems());
        assertEquals(3500, r.getTotal());
        assertEquals(2, r.getDetalles().size());
        assertEquals(2000, r.getDetalles().get(0).getSubtotal());
        assertNotNull(r.getFecha());

        // Cada detalle queda apuntando a su orden (lado dueño de la relación)
        ArgumentCaptor<Orden> captor = ArgumentCaptor.forClass(Orden.class);
        verify(ordenRepo).save(captor.capture());
        captor.getValue().getDetalles().forEach(d -> assertSame(captor.getValue(), d.getOrden()));
    }

    @Test
    @DisplayName("CREAR: SIN DATOS DEL TOKEN IGUAL CREA LA ORDEN (CORREO Y NOMBRE VACÍOS)")
    void crearSinDatosDelToken() {
        Carrito carrito = new Carrito(1L, 7L, LocalDateTime.now(), new ArrayList<>());
        carrito.getItems().add(new ItemCarrito(null, carrito, 5L, "God of War", 1000, 1));
        when(ordenRepo.save(any(Orden.class))).thenAnswer(inv -> inv.getArgument(0));

        OrdenResponseDTO r = ordenService.crearDesdeCarrito(carrito, null);

        assertNull(r.getCorreoUsuario());
        assertEquals(1000, r.getTotal());
    }

    @Test
    @DisplayName("LISTAR TODAS: DEVUELVE LAS ÓRDENES DE TODOS LOS USUARIOS")
    void listarTodas() {
        when(ordenRepo.findAllByOrderByFechaDesc()).thenReturn(List.of(ordenDe(2L, 8L), ordenDe(1L, 7L)));

        List<OrdenResponseDTO> r = ordenService.listarTodas();

        assertEquals(2, r.size());
        assertEquals(2L, r.get(0).getId());
    }

    @Test
    @DisplayName("MIS COMPRAS: SOLO BUSCA LAS ÓRDENES DEL USUARIO INDICADO")
    void listarDeUsuario() {
        when(ordenRepo.findByUsuarioIdOrderByFechaDesc(7L)).thenReturn(List.of(ordenDe(1L, 7L)));

        List<OrdenResponseDTO> r = ordenService.listarDeUsuario(7L);

        assertEquals(1, r.size());
        assertEquals(7L, r.get(0).getUsuarioId());
        verify(ordenRepo, never()).findAllByOrderByFechaDesc();
    }

    @Test
    @DisplayName("OBTENER: EL CLIENTE VE SU PROPIA ORDEN")
    void obtener_propia() {
        when(ordenRepo.findById(1L)).thenReturn(Optional.of(ordenDe(1L, 7L)));

        OrdenResponseDTO r = ordenService.obtener(1L, 7L, false);

        assertEquals("God of War", r.getDetalles().get(0).getNombreProducto());
    }

    @Test
    @DisplayName("OBTENER: UN CLIENTE NO PUEDE VER LA ORDEN DE OTRO (403)")
    void obtener_deOtroCliente() {
        when(ordenRepo.findById(1L)).thenReturn(Optional.of(ordenDe(1L, 8L)));

        assertThrows(AccessDeniedException.class, () -> ordenService.obtener(1L, 7L, false));
    }

    @Test
    @DisplayName("OBTENER: EL VENDEDOR VE LA ORDEN DE CUALQUIER CLIENTE")
    void obtener_vendedor() {
        when(ordenRepo.findById(1L)).thenReturn(Optional.of(ordenDe(1L, 8L)));

        assertEquals(8L, ordenService.obtener(1L, 3L, true).getUsuarioId());
    }

    @Test
    @DisplayName("OBTENER: SI NO EXISTE LANZA 404")
    void obtener_noExiste() {
        when(ordenRepo.findById(99L)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () -> ordenService.obtener(99L, 7L, true));
    }
}
