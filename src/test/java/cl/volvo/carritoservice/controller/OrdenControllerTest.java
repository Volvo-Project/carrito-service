package cl.volvo.carritoservice.controller;

import cl.volvo.carritoservice.config.SecurityConfig;
import cl.volvo.carritoservice.dto.DetalleOrdenResponseDTO;
import cl.volvo.carritoservice.dto.OrdenResponseDTO;
import cl.volvo.carritoservice.exception.RecursoNoEncontradoException;
import cl.volvo.carritoservice.service.OrdenService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrdenController.class)
@Import(SecurityConfig.class)
@DisplayName("PRUEBAS DEL CONTROLLER DE ÓRDENES (ROLES CON JWT)")
class OrdenControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrdenService ordenService;

    @Value("${jwt.secret}")
    private String secret;

    private final OrdenResponseDTO orden = new OrdenResponseDTO(1L, 7L, "ana@volvo.cl", "Ana", LocalDateTime.now(), 2, 2000,
            List.of(new DetalleOrdenResponseDTO(5L, "God of War", 1000, 2, 2000)));

    private String token(Long id, String rol) {
        return "Bearer " + Jwts.builder().subject("u" + id + "@volvo.cl").claim("id", id).claim("rol", rol)
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8))).compact();
    }

    // ===================== GET /ordenes (vista del vendedor) =====================

    @Test
    @DisplayName("GET ORDENES: EL VENDEDOR VE TODAS LAS ÓRDENES (200)")
    void listar_vendedor() throws Exception {
        when(ordenService.listarTodas()).thenReturn(List.of(orden));

        mockMvc.perform(get("/api/v1/ordenes").header("Authorization", token(3L, "VENDEDOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombreUsuario").value("Ana"))
                .andExpect(jsonPath("$[0].detalles[0].nombreProducto").value("God of War"));
    }

    @Test
    @DisplayName("GET ORDENES: EL ADMIN TAMBIÉN PUEDE (200)")
    void listar_admin() throws Exception {
        when(ordenService.listarTodas()).thenReturn(List.of(orden));

        mockMvc.perform(get("/api/v1/ordenes").header("Authorization", token(1L, "ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("GET ORDENES: UN CLIENTE NO PUEDE VER LAS ÓRDENES DE TODOS (403)")
    void listar_cliente() throws Exception {
        mockMvc.perform(get("/api/v1/ordenes").header("Authorization", token(7L, "CLIENTE")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(ordenService);
    }

    @Test
    @DisplayName("GET ORDENES: SIN TOKEN RESPONDE 403")
    void listar_sinToken() throws Exception {
        mockMvc.perform(get("/api/v1/ordenes")).andExpect(status().isForbidden());
        verifyNoInteractions(ordenService);
    }

    // ===================== GET /ordenes/mias =====================

    @Test
    @DisplayName("GET MIAS: EL CLIENTE VE SUS COMPRAS; EL ID SALE DEL TOKEN (200)")
    void mias_cliente() throws Exception {
        when(ordenService.listarDeUsuario(7L)).thenReturn(List.of(orden));

        mockMvc.perform(get("/api/v1/ordenes/mias").header("Authorization", token(7L, "CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].total").value(2000));
        verify(ordenService).listarDeUsuario(7L);
    }

    @Test
    @DisplayName("GET MIAS: UN VENDEDOR NO TIENE COMPRAS PROPIAS (403)")
    void mias_vendedor() throws Exception {
        mockMvc.perform(get("/api/v1/ordenes/mias").header("Authorization", token(3L, "VENDEDOR")))
                .andExpect(status().isForbidden());
    }

    // ===================== GET /ordenes/{id} =====================

    @Test
    @DisplayName("GET POR ID: EL CLIENTE PIDE SU ORDEN (puedeVerTodas = false)")
    void obtener_cliente() throws Exception {
        when(ordenService.obtener(1L, 7L, false)).thenReturn(orden);

        mockMvc.perform(get("/api/v1/ordenes/1").header("Authorization", token(7L, "CLIENTE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1));
        verify(ordenService).obtener(1L, 7L, false);
    }

    @Test
    @DisplayName("GET POR ID: EL VENDEDOR PIDE CUALQUIER ORDEN (puedeVerTodas = true)")
    void obtener_vendedor() throws Exception {
        when(ordenService.obtener(1L, 3L, true)).thenReturn(orden);

        mockMvc.perform(get("/api/v1/ordenes/1").header("Authorization", token(3L, "VENDEDOR")))
                .andExpect(status().isOk());
        verify(ordenService).obtener(1L, 3L, true);
    }

    @Test
    @DisplayName("GET POR ID: ORDEN DE OTRO CLIENTE RESPONDE 403")
    void obtener_deOtro() throws Exception {
        when(ordenService.obtener(1L, 7L, false)).thenThrow(new AccessDeniedException("NO ES SUYA"));

        mockMvc.perform(get("/api/v1/ordenes/1").header("Authorization", token(7L, "CLIENTE")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GET POR ID: ORDEN INEXISTENTE RESPONDE 404")
    void obtener_noExiste() throws Exception {
        when(ordenService.obtener(99L, 3L, true)).thenThrow(new RecursoNoEncontradoException("Orden", 99L));

        mockMvc.perform(get("/api/v1/ordenes/99").header("Authorization", token(3L, "VENDEDOR")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.ERROR").value("ORDEN CON EL ID 99 NO ENCONTRADO"));
    }
}
