package cl.volvo.carritoservice.client;

import cl.volvo.carritoservice.dto.ProductoDTO;
import cl.volvo.carritoservice.exception.RecursoNoEncontradoException;
import cl.volvo.carritoservice.exception.ServicioNoDisponibleException;
import cl.volvo.carritoservice.exception.StockInsuficienteException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

/**
 * MockRestServiceServer hace de "producto-service falso": responde lo que le digamos
 * sin levantar el otro microservicio. Así se prueba que cada respuesta HTTP se traduce
 * a la excepción correcta.
 */
@DisplayName("PRUEBAS DEL CLIENTE HTTP HACIA PRODUCTO-SERVICE")
class ProductoClientTest {

    private static final String BASE = "http://producto-service";

    private MockRestServiceServer server;
    private ProductoClient productoClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl(BASE);
        server = MockRestServiceServer.bindTo(builder).build();
        productoClient = new ProductoClient(builder.build());
    }

    // ===================== OBTENER PRODUCTO =====================

    @Test
    @DisplayName("OBTENER: 200 SE CONVIERTE EN ProductoDTO (IGNORA LOS CAMPOS QUE NO USAMOS)")
    void obtener_ok() {
        server.expect(requestTo(BASE + "/api/v1/productos/5"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("""
                        {"id":5,"codigo":"GOW","nombre":"God of War","precio":29990,"stock":10,
                         "esGratis":false,"imagen":"/gow.jpg","categoria":"Acción"}
                        """, MediaType.APPLICATION_JSON));

        ProductoDTO p = productoClient.obtenerProducto(5L);

        assertEquals("God of War", p.getNombre());
        assertEquals(29990, p.getPrecio());
        assertEquals(10, p.getStock());
        server.verify();
    }

    @Test
    @DisplayName("OBTENER: 404 SE TRADUCE A RecursoNoEncontradoException")
    void obtener_404() {
        server.expect(requestTo(BASE + "/api/v1/productos/99")).andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThrows(RecursoNoEncontradoException.class, () -> productoClient.obtenerProducto(99L));
    }

    @Test
    @DisplayName("OBTENER: SIN CONEXIÓN SE TRADUCE A ServicioNoDisponibleException")
    void obtener_sinConexion() {
        server.expect(requestTo(BASE + "/api/v1/productos/5"))
                .andRespond(withException(new IOException("Connection refused")));

        assertThrows(ServicioNoDisponibleException.class, () -> productoClient.obtenerProducto(5L));
    }

    // ===================== DESCONTAR STOCK =====================

    @Test
    @DisplayName("DESCONTAR: HACE PATCH CON LA CANTIDAD Y REENVÍA EL TOKEN")
    void descontar_ok() {
        server.expect(requestTo(BASE + "/api/v1/productos/5/descontar-stock?cantidad=2"))
                .andExpect(method(HttpMethod.PATCH))
                .andExpect(header("Authorization", "Bearer abc"))
                .andRespond(withSuccess());

        assertDoesNotThrow(() -> productoClient.descontarStock(5L, 2, "Bearer abc"));
        server.verify();
    }

    @Test
    @DisplayName("DESCONTAR: 409 SE TRADUCE A StockInsuficienteException")
    void descontar_409() {
        server.expect(requestTo(BASE + "/api/v1/productos/5/descontar-stock?cantidad=50"))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        assertThrows(StockInsuficienteException.class, () -> productoClient.descontarStock(5L, 50, "Bearer abc"));
    }

    @Test
    @DisplayName("DESCONTAR: 403 SE TRADUCE A AccessDeniedException")
    void descontar_403() {
        server.expect(requestTo(BASE + "/api/v1/productos/5/descontar-stock?cantidad=1"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThrows(AccessDeniedException.class, () -> productoClient.descontarStock(5L, 1, "Bearer abc"));
    }

    @Test
    @DisplayName("DESCONTAR: 404 SE TRADUCE A RecursoNoEncontradoException")
    void descontar_404() {
        server.expect(requestTo(BASE + "/api/v1/productos/99/descontar-stock?cantidad=1"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        assertThrows(RecursoNoEncontradoException.class, () -> productoClient.descontarStock(99L, 1, "Bearer abc"));
    }
}
