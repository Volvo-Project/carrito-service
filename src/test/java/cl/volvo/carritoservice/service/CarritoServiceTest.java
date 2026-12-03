package cl.volvo.carritoservice.service;

import cl.volvo.carritoservice.client.ProductoClient;
import cl.volvo.carritoservice.dto.ActualizarCantidadRequestDTO;
import cl.volvo.carritoservice.dto.AgregarItemRequestDTO;
import cl.volvo.carritoservice.dto.CarritoResponseDTO;
import cl.volvo.carritoservice.dto.OrdenResponseDTO;
import cl.volvo.carritoservice.dto.UsuarioTokenDTO;
import cl.volvo.carritoservice.dto.ProductoDTO;
import cl.volvo.carritoservice.exception.CarritoVacioException;
import cl.volvo.carritoservice.exception.RecursoNoEncontradoException;
import cl.volvo.carritoservice.exception.ServicioNoDisponibleException;
import cl.volvo.carritoservice.exception.StockInsuficienteException;
import cl.volvo.carritoservice.model.Carrito;
import cl.volvo.carritoservice.model.ItemCarrito;
import cl.volvo.carritoservice.repository.CarritoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("PRUEBAS UNITARIAS DEL SERVICE DEL CARRITO")
class CarritoServiceTest {

    @Mock
    private CarritoRepository carritoRepo;

    @Mock
    private ProductoClient productoClient;

    @Mock
    private OrdenService ordenService;

    @InjectMocks
    private CarritoService carritoService;

    private Carrito carrito;
    private ProductoDTO godOfWar;

    @BeforeEach
    void setUp() {
        carrito = new Carrito(1L, 7L, LocalDateTime.now(), new ArrayList<>());
        godOfWar = new ProductoDTO(5L, "God of War", 1000, 3);
    }

    /** Agrega un item directamente a la lista, como si ya estuviera guardado. */
    private void ponerEnCarrito(Long productoId, int cantidad, int precio) {
        carrito.getItems().add(new ItemCarrito(null, carrito, productoId, "Juego " + productoId, precio, cantidad));
    }

    /** El save del repositorio devuelve lo mismo que recibe. */
    private void saveDevuelveLoMismo() {
        when(carritoRepo.save(any(Carrito.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    // ===================== OBTENER =====================

    @Test
    @DisplayName("OBTENER: SI EL USUARIO NO TIENE CARRITO, SE CREA UNO VACÍO")
    void obtener_creaCarritoNuevo() {
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.empty());
        saveDevuelveLoMismo();

        CarritoResponseDTO r = carritoService.obtenerCarrito(7L);

        assertEquals(7L, r.getUsuarioId());
        assertEquals(0, r.getTotalItems());
        assertEquals(0, r.getTotal());
        assertNotNull(r.getFechaActualizacion());
        verify(carritoRepo).save(any(Carrito.class));
    }

    @Test
    @DisplayName("OBTENER: CALCULA SUBTOTALES, TOTAL Y CANTIDAD DE ITEMS")
    void obtener_calculaTotales() {
        ponerEnCarrito(5L, 2, 1000);
        ponerEnCarrito(6L, 1, 500);
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.of(carrito));

        CarritoResponseDTO r = carritoService.obtenerCarrito(7L);

        assertEquals(2000, r.getItems().get(0).getSubtotal());
        assertEquals(3, r.getTotalItems());
        assertEquals(2500, r.getTotal());
        verify(carritoRepo, never()).save(any());
    }

    // ===================== AGREGAR =====================

    @Test
    @DisplayName("AGREGAR: PRODUCTO NUEVO QUEDA EN EL CARRITO CON NOMBRE Y PRECIO DE PRODUCTO-SERVICE")
    void agregar_productoNuevo() {
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.of(carrito));
        when(productoClient.obtenerProducto(5L)).thenReturn(godOfWar);
        saveDevuelveLoMismo();

        CarritoResponseDTO r = carritoService.agregarItem(7L, new AgregarItemRequestDTO(5L, 2));

        assertEquals(1, r.getItems().size());
        assertEquals("God of War", r.getItems().get(0).getNombreProducto());
        assertEquals(2000, r.getTotal());
        assertSame(carrito, carrito.getItems().get(0).getCarrito());
    }

    @Test
    @DisplayName("AGREGAR: SI EL PRODUCTO YA ESTABA, SUMA LA CANTIDAD")
    void agregar_productoExistente_sumaCantidad() {
        ponerEnCarrito(5L, 1, 1000);
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.of(carrito));
        when(productoClient.obtenerProducto(5L)).thenReturn(godOfWar);
        saveDevuelveLoMismo();

        CarritoResponseDTO r = carritoService.agregarItem(7L, new AgregarItemRequestDTO(5L, 2));

        assertEquals(1, r.getItems().size());
        assertEquals(3, r.getItems().get(0).getCantidad());
    }

    @Test
    @DisplayName("AGREGAR: VALIDA EL STOCK CONTRA LA CANTIDAD TOTAL (LO QUE HABÍA + LO NUEVO)")
    void agregar_sinStockSumandoLoQueHabia() {
        ponerEnCarrito(5L, 2, 1000);   // stock 3: 2 + 2 = 4 no alcanza
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.of(carrito));
        when(productoClient.obtenerProducto(5L)).thenReturn(godOfWar);

        assertThrows(StockInsuficienteException.class,
                () -> carritoService.agregarItem(7L, new AgregarItemRequestDTO(5L, 2)));

        assertEquals(2, carrito.getItems().get(0).getCantidad());
        verify(carritoRepo, never()).save(any());
    }

    @Test
    @DisplayName("AGREGAR: SI EL PRODUCTO NO EXISTE EN PRODUCTO-SERVICE, LANZA 404 Y NO GUARDA")
    void agregar_productoNoExiste() {
        when(productoClient.obtenerProducto(99L)).thenThrow(new RecursoNoEncontradoException("Producto", 99L));

        assertThrows(RecursoNoEncontradoException.class,
                () -> carritoService.agregarItem(7L, new AgregarItemRequestDTO(99L, 1)));

        verify(carritoRepo, never()).save(any());
    }

    @Test
    @DisplayName("AGREGAR: SI PRODUCTO-SERVICE ESTÁ CAÍDO, PROPAGA SERVICIO NO DISPONIBLE")
    void agregar_productoServiceCaido() {
        when(productoClient.obtenerProducto(5L)).thenThrow(new ServicioNoDisponibleException("caído"));

        assertThrows(ServicioNoDisponibleException.class,
                () -> carritoService.agregarItem(7L, new AgregarItemRequestDTO(5L, 1)));
    }

    // ===================== ACTUALIZAR =====================

    @Test
    @DisplayName("ACTUALIZAR: CAMBIA LA CANTIDAD SI HAY STOCK")
    void actualizar_ok() {
        ponerEnCarrito(5L, 1, 1000);
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.of(carrito));
        when(productoClient.obtenerProducto(5L)).thenReturn(godOfWar);
        saveDevuelveLoMismo();

        CarritoResponseDTO r = carritoService.actualizarCantidad(7L, 5L, new ActualizarCantidadRequestDTO(3));

        assertEquals(3, r.getTotalItems());
        assertEquals(3000, r.getTotal());
    }

    @Test
    @DisplayName("ACTUALIZAR: SI PIDE MÁS QUE EL STOCK, LANZA STOCK INSUFICIENTE")
    void actualizar_sinStock() {
        ponerEnCarrito(5L, 1, 1000);
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.of(carrito));
        when(productoClient.obtenerProducto(5L)).thenReturn(godOfWar);

        assertThrows(StockInsuficienteException.class,
                () -> carritoService.actualizarCantidad(7L, 5L, new ActualizarCantidadRequestDTO(10)));
    }

    @Test
    @DisplayName("ACTUALIZAR: SI EL PRODUCTO NO ESTÁ EN EL CARRITO, LANZA 404 SIN LLAMAR A PRODUCTO-SERVICE")
    void actualizar_itemNoEnCarrito() {
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.of(carrito));

        assertThrows(RecursoNoEncontradoException.class,
                () -> carritoService.actualizarCantidad(7L, 5L, new ActualizarCantidadRequestDTO(1)));

        verifyNoInteractions(productoClient);
    }

    // ===================== ELIMINAR / VACIAR =====================

    @Test
    @DisplayName("ELIMINAR: QUITA SOLO EL PRODUCTO INDICADO")
    void eliminar_ok() {
        ponerEnCarrito(5L, 1, 1000);
        ponerEnCarrito(6L, 1, 500);
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.of(carrito));
        saveDevuelveLoMismo();

        CarritoResponseDTO r = carritoService.eliminarItem(7L, 5L);

        assertEquals(1, r.getItems().size());
        assertEquals(6L, r.getItems().get(0).getProductoId());
    }

    @Test
    @DisplayName("ELIMINAR: SI EL PRODUCTO NO ESTÁ EN EL CARRITO, LANZA 404")
    void eliminar_noExiste() {
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.of(carrito));

        assertThrows(RecursoNoEncontradoException.class, () -> carritoService.eliminarItem(7L, 99L));
    }

    @Test
    @DisplayName("VACIAR: DEJA EL CARRITO SIN ITEMS")
    void vaciar_ok() {
        ponerEnCarrito(5L, 2, 1000);
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.of(carrito));
        saveDevuelveLoMismo();

        CarritoResponseDTO r = carritoService.vaciar(7L);

        assertTrue(r.getItems().isEmpty());
        assertEquals(0, r.getTotal());
    }

    // ===================== CONFIRMAR =====================

    @Test
    @DisplayName("CONFIRMAR: DESCUENTA STOCK CON EL TOKEN, CREA LA ORDEN CON LOS ITEMS Y VACÍA EL CARRITO")
    void confirmar_ok() {
        ponerEnCarrito(5L, 2, 1000);
        UsuarioTokenDTO ana = new UsuarioTokenDTO("ana@volvo.cl", "Ana");
        OrdenResponseDTO ordenCreada = new OrdenResponseDTO(10L, 7L, "ana@volvo.cl", "Ana",
                LocalDateTime.now(), 2, 2000, List.of());
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.of(carrito));
        when(productoClient.obtenerProducto(5L)).thenReturn(godOfWar);
        saveDevuelveLoMismo();
        // La orden se tiene que crear ANTES de vaciar: en ese momento el carrito aún tiene su item
        when(ordenService.crearDesdeCarrito(same(carrito), eq(ana))).thenAnswer(inv -> {
            assertEquals(1, carrito.getItems().size());
            return ordenCreada;
        });

        OrdenResponseDTO orden = carritoService.confirmar(7L, "Bearer abc", ana);

        assertEquals(10L, orden.getId());
        assertEquals(2000, orden.getTotal());
        assertTrue(carrito.getItems().isEmpty());
        verify(productoClient).descontarStock(5L, 2, "Bearer abc");
    }

    @Test
    @DisplayName("CONFIRMAR: CON EL CARRITO VACÍO LANZA CARRITO VACÍO")
    void confirmar_vacio() {
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.of(carrito));

        assertThrows(CarritoVacioException.class, () -> carritoService.confirmar(7L, "Bearer abc", null));
        verifyNoInteractions(productoClient, ordenService);
    }

    @Test
    @DisplayName("CONFIRMAR: SI UN PRODUCTO NO TIENE STOCK, NO SE DESCUENTA NINGUNO")
    void confirmar_unoSinStock_noDescuentaNada() {
        ponerEnCarrito(5L, 1, 1000);
        ponerEnCarrito(6L, 10, 500);
        when(carritoRepo.findByUsuarioId(7L)).thenReturn(Optional.of(carrito));
        when(productoClient.obtenerProducto(5L)).thenReturn(godOfWar);
        when(productoClient.obtenerProducto(6L)).thenReturn(new ProductoDTO(6L, "Halo", 500, 2));

        assertThrows(StockInsuficienteException.class, () -> carritoService.confirmar(7L, "Bearer abc", null));

        verify(productoClient, never()).descontarStock(anyLong(), anyInt(), anyString());
        verifyNoInteractions(ordenService);
        assertEquals(2, carrito.getItems().size());
    }
}
