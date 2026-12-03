package cl.volvo.carritoservice.controller;

import cl.volvo.carritoservice.config.SecurityConfig;
import cl.volvo.carritoservice.dto.ActualizarCantidadRequestDTO;
import cl.volvo.carritoservice.dto.AgregarItemRequestDTO;
import cl.volvo.carritoservice.dto.CarritoResponseDTO;
import cl.volvo.carritoservice.dto.DetalleOrdenResponseDTO;
import cl.volvo.carritoservice.dto.OrdenResponseDTO;
import cl.volvo.carritoservice.dto.UsuarioTokenDTO;
import cl.volvo.carritoservice.dto.ItemCarritoResponseDTO;
import cl.volvo.carritoservice.exception.CarritoVacioException;
import cl.volvo.carritoservice.exception.RecursoNoEncontradoException;
import cl.volvo.carritoservice.exception.ServicioNoDisponibleException;
import cl.volvo.carritoservice.exception.StockInsuficienteException;
import cl.volvo.carritoservice.service.CarritoService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Se usan tokens JWT REALES firmados con el secreto de los tests (src/test/resources/application.properties),
 * así se prueba también el JwtFilter: que el id del usuario salga del token y que se respeten los roles.
 */
@WebMvcTest(CarritoController.class)
@Import(SecurityConfig.class)
@DisplayName("PRUEBAS DEL CONTROLLER DEL CARRITO (CON JWT)")
class CarritoControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private CarritoService carritoService;

    @Value("${jwt.secret}")
    private String secret;

    private CarritoResponseDTO carritoConItem;
    private String tokenCliente;

    @BeforeEach
    void setUp() {
        carritoConItem = new CarritoResponseDTO(1L, 7L,
                List.of(new ItemCarritoResponseDTO(5L, "God of War", 1000, 2, 2000)),
                2, 2000, LocalDateTime.now());
        tokenCliente = token(7L, "CLIENTE");
    }

    /** Genera un token igual a los de auth-service: subject = correo, claims "id" y "rol". */
    private String token(Long id, String rol) {
        return "Bearer " + Jwts.builder()
                .subject("usuario" + id + "@volvo.cl")
                .claim("id", id)
                .claim("rol", rol)
                .claim("nombre", "Ana")
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    // ===================== SEGURIDAD =====================

    @Test
    @DisplayName("SIN TOKEN RESPONDE 403 Y NO LLAMA AL SERVICE")
    void sinToken() throws Exception {
        mockMvc.perform(get("/api/v1/carritos")).andExpect(status().isForbidden());
        verifyNoInteractions(carritoService);
    }

    @Test
    @DisplayName("TOKEN CON FIRMA FALSA RESPONDE 403")
    void tokenFalso() throws Exception {
        String falso = "Bearer " + Jwts.builder().claim("id", 7L).claim("rol", "CLIENTE")
                .signWith(Keys.hmacShaKeyFor("OtroSecretoQueNoEsElDelSistema1234567890XYZ".getBytes(StandardCharsets.UTF_8)))
                .compact();

        mockMvc.perform(get("/api/v1/carritos").header("Authorization", falso)).andExpect(status().isForbidden());
        verifyNoInteractions(carritoService);
    }

    @Test
    @DisplayName("UN VENDEDOR NO PUEDE USAR EL CARRITO (403)")
    void vendedorNoPuede() throws Exception {
        mockMvc.perform(get("/api/v1/carritos").header("Authorization", token(3L, "VENDEDOR")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(carritoService);
    }

    @Test
    @DisplayName("EL ID DEL USUARIO SE TOMA DEL TOKEN, NO DE LA URL")
    void idDesdeElToken() throws Exception {
        when(carritoService.obtenerCarrito(42L)).thenReturn(carritoConItem);

        mockMvc.perform(get("/api/v1/carritos").header("Authorization", token(42L, "CLIENTE")))
                .andExpect(status().isOk());

        verify(carritoService).obtenerCarrito(42L);
    }

    @Test
    @DisplayName("CORS: EL FRONT EN localhost:5173 PUEDE LLAMAR A LA API")
    void cors_frontPermitido() throws Exception {
        mockMvc.perform(options("/api/v1/carritos")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }

    @Test
    @DisplayName("CORS: UN SITIO DESCONOCIDO ES RECHAZADO (403)")
    void cors_sitioDesconocido() throws Exception {
        mockMvc.perform(options("/api/v1/carritos")
                        .header("Origin", "http://sitio-malicioso.com")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }

    // ===================== ENDPOINTS =====================

    @Test
    @DisplayName("GET: DEVUELVE EL CARRITO (200)")
    void obtener() throws Exception {
        when(carritoService.obtenerCarrito(7L)).thenReturn(carritoConItem);

        mockMvc.perform(get("/api/v1/carritos").header("Authorization", tokenCliente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuarioId").value(7))
                .andExpect(jsonPath("$.total").value(2000))
                .andExpect(jsonPath("$.items[0].nombreProducto").value("God of War"));
    }

    @Test
    @DisplayName("POST ITEMS: AGREGA UN PRODUCTO (200)")
    void agregar() throws Exception {
        when(carritoService.agregarItem(eq(7L), any(AgregarItemRequestDTO.class))).thenReturn(carritoConItem);

        mockMvc.perform(post("/api/v1/carritos/items").header("Authorization", tokenCliente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AgregarItemRequestDTO(5L, 2))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(2));
    }

    @Test
    @DisplayName("POST ITEMS: CANTIDAD 0 RESPONDE 400 Y NO LLAMA AL SERVICE")
    void agregar_cantidadInvalida() throws Exception {
        mockMvc.perform(post("/api/v1/carritos/items").header("Authorization", tokenCliente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AgregarItemRequestDTO(5L, 0))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.cantidad").value("LA CANTIDAD MINIMA ES 1"));

        verifyNoInteractions(carritoService);
    }

    @Test
    @DisplayName("POST ITEMS: SIN STOCK RESPONDE 409")
    void agregar_sinStock() throws Exception {
        when(carritoService.agregarItem(eq(7L), any()))
                .thenThrow(new StockInsuficienteException("God of War", 3, 10));

        mockMvc.perform(post("/api/v1/carritos/items").header("Authorization", tokenCliente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AgregarItemRequestDTO(5L, 10))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.ERROR").value("STOCK INSUFICIENTE PARA: GOD OF WAR, DISPONIBLE: 3, SOLICITADO: 10"));
    }

    @Test
    @DisplayName("POST ITEMS: PRODUCTO INEXISTENTE RESPONDE 404")
    void agregar_productoNoExiste() throws Exception {
        when(carritoService.agregarItem(eq(7L), any()))
                .thenThrow(new RecursoNoEncontradoException("Producto", 99L));

        mockMvc.perform(post("/api/v1/carritos/items").header("Authorization", tokenCliente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AgregarItemRequestDTO(99L, 1))))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("POST ITEMS: PRODUCTO-SERVICE CAÍDO RESPONDE 503")
    void agregar_productoServiceCaido() throws Exception {
        when(carritoService.agregarItem(eq(7L), any()))
                .thenThrow(new ServicioNoDisponibleException("El catálogo no está disponible, intente más tarde"));

        mockMvc.perform(post("/api/v1/carritos/items").header("Authorization", tokenCliente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new AgregarItemRequestDTO(5L, 1))))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    @DisplayName("PUT ITEMS: CAMBIA LA CANTIDAD (200)")
    void actualizar() throws Exception {
        when(carritoService.actualizarCantidad(eq(7L), eq(5L), any(ActualizarCantidadRequestDTO.class)))
                .thenReturn(carritoConItem);

        mockMvc.perform(put("/api/v1/carritos/items/5").header("Authorization", tokenCliente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ActualizarCantidadRequestDTO(2))))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("PUT ITEMS: ID DE PRODUCTO NO NUMÉRICO RESPONDE 400")
    void actualizar_idInvalido() throws Exception {
        mockMvc.perform(put("/api/v1/carritos/items/abc").header("Authorization", tokenCliente)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ActualizarCantidadRequestDTO(2))))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("DELETE ITEMS: QUITA UN PRODUCTO (200)")
    void eliminar() throws Exception {
        when(carritoService.eliminarItem(7L, 5L)).thenReturn(carritoConItem);

        mockMvc.perform(delete("/api/v1/carritos/items/5").header("Authorization", tokenCliente))
                .andExpect(status().isOk());
        verify(carritoService).eliminarItem(7L, 5L);
    }

    @Test
    @DisplayName("DELETE ITEMS: PRODUCTO QUE NO ESTÁ EN EL CARRITO RESPONDE 404")
    void eliminar_noExiste() throws Exception {
        when(carritoService.eliminarItem(anyLong(), anyLong()))
                .thenThrow(new RecursoNoEncontradoException("Producto en el carrito", 99L));

        mockMvc.perform(delete("/api/v1/carritos/items/99").header("Authorization", tokenCliente))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("DELETE: VACÍA EL CARRITO (200)")
    void vaciar() throws Exception {
        when(carritoService.vaciar(7L))
                .thenReturn(new CarritoResponseDTO(1L, 7L, List.of(), 0, 0, LocalDateTime.now()));

        mockMvc.perform(delete("/api/v1/carritos").header("Authorization", tokenCliente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    @DisplayName("POST CONFIRMAR: CREA LA ORDEN Y REENVÍA EL TOKEN AL SERVICE (201)")
    void confirmar() throws Exception {
        OrdenResponseDTO orden = new OrdenResponseDTO(10L, 7L, "usuario7@volvo.cl", "Ana", LocalDateTime.now(), 2, 2000,
                List.of(new DetalleOrdenResponseDTO(5L, "God of War", 1000, 2, 2000)));
        when(carritoService.confirmar(eq(7L), eq(tokenCliente), any())).thenReturn(orden);

        mockMvc.perform(post("/api/v1/carritos/confirmar").header("Authorization", tokenCliente))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.total").value(2000));

        // El correo y el nombre del token llegan al service para guardarlos en la orden
        verify(carritoService).confirmar(7L, tokenCliente, new UsuarioTokenDTO("usuario7@volvo.cl", "Ana"));
    }

    @Test
    @DisplayName("POST CONFIRMAR: CARRITO VACÍO RESPONDE 400")
    void confirmar_vacio() throws Exception {
        when(carritoService.confirmar(eq(7L), any(), any())).thenThrow(new CarritoVacioException());

        mockMvc.perform(post("/api/v1/carritos/confirmar").header("Authorization", tokenCliente))
                .andExpect(status().isBadRequest());
    }
}
