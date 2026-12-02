package cl.volvo.carritoservice.client;

import cl.volvo.carritoservice.dto.ProductoDTO;
import cl.volvo.carritoservice.exception.RecursoNoEncontradoException;
import cl.volvo.carritoservice.exception.ServicioNoDisponibleException;
import cl.volvo.carritoservice.exception.StockInsuficienteException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

@Slf4j
@Component
@RequiredArgsConstructor
public class ProductoClient {

    private final RestClient productoRestClient;

    public ProductoDTO obtenerProducto(Long productoId) {
        try {
            return productoRestClient.get()
                    .uri("/api/v1/productos/{id}", productoId)
                    .retrieve()
                    .body(ProductoDTO.class);

        } catch (HttpClientErrorException.NotFound ex) {
            throw new RecursoNoEncontradoException("Producto", productoId);

        } catch (ResourceAccessException ex) {
            log.error("NO SE PUDO CONECTAR CON PRODUCTO-SERVICE: {}", ex.getMessage());
            throw new ServicioNoDisponibleException("El catálogo no está disponible, intente más tarde");
        }
    }

    /**
     * PATCH /api/v1/productos/{id}/descontar-stock?cantidad=N
     * producto-service exige JWT con rol ADMIN o CLIENTE, por eso se reenvía el token del usuario.
     */
    public void descontarStock(Long productoId, Integer cantidad, String authorization) {
        try {
            productoRestClient.patch()
                    .uri("/api/v1/productos/{id}/descontar-stock?cantidad={cantidad}", productoId, cantidad)
                    .headers(headers -> {
                        if (authorization != null) {
                            headers.set(HttpHeaders.AUTHORIZATION, authorization);
                        }
                    })
                    .retrieve()
                    .toBodilessEntity();

        } catch (HttpClientErrorException.NotFound ex) {
            throw new RecursoNoEncontradoException("Producto", productoId);

        } catch (HttpClientErrorException.Conflict ex) {
            throw new StockInsuficienteException("STOCK INSUFICIENTE PARA EL PRODUCTO CON ID " + productoId);

        } catch (HttpClientErrorException.Unauthorized | HttpClientErrorException.Forbidden ex) {
            throw new AccessDeniedException("PRODUCTO-SERVICE RECHAZÓ EL TOKEN AL DESCONTAR STOCK");

        } catch (ResourceAccessException ex) {
            log.error("NO SE PUDO CONECTAR CON PRODUCTO-SERVICE: {}", ex.getMessage());
            throw new ServicioNoDisponibleException("El catálogo no está disponible, intente más tarde");
        }
    }
}