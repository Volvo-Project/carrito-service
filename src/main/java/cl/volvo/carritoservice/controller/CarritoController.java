package cl.volvo.carritoservice.controller;

import cl.volvo.carritoservice.dto.ActualizarCantidadRequestDTO;
import cl.volvo.carritoservice.dto.AgregarItemRequestDTO;
import cl.volvo.carritoservice.dto.CarritoResponseDTO;
import cl.volvo.carritoservice.dto.OrdenResponseDTO;
import cl.volvo.carritoservice.dto.UsuarioTokenDTO;
import cl.volvo.carritoservice.service.CarritoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/v1/carritos")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('CLIENTE','ADMIN')")
@Tag(name = "Carrito", description = "CARRITO DE COMPRAS DEL USUARIO AUTENTICADO")
public class CarritoController {

    private final CarritoService carritoService;

    @GetMapping
    @Operation(summary = "Ver el carrito del usuario autenticado")
    public ResponseEntity<CarritoResponseDTO> obtener(@AuthenticationPrincipal Long usuarioId) {
        log.info("GET /api/v1/carritos - USUARIO {}", usuarioId);
        return ResponseEntity.ok(carritoService.obtenerCarrito(usuarioId));
    }

    @PostMapping("/items")
    @Operation(summary = "Agregar un producto al carrito (valida existencia y stock)")
    public ResponseEntity<CarritoResponseDTO> agregarItem(@AuthenticationPrincipal Long usuarioId,
                                                          @Valid @RequestBody AgregarItemRequestDTO dto) {
        log.info("POST /api/v1/carritos/items - USUARIO {} PRODUCTO {} CANTIDAD {}",
                usuarioId, dto.getProductoId(), dto.getCantidad());
        return ResponseEntity.ok(carritoService.agregarItem(usuarioId, dto));
    }

    @PutMapping("/items/{productoId}")
    @Operation(summary = "Cambiar la cantidad de un producto del carrito (revalida stock)")
    public ResponseEntity<CarritoResponseDTO> actualizarCantidad(@AuthenticationPrincipal Long usuarioId,
                                                                 @PathVariable Long productoId,
                                                                 @Valid @RequestBody ActualizarCantidadRequestDTO dto) {
        log.info("PUT /api/v1/carritos/items/{} - USUARIO {} CANTIDAD {}", productoId, usuarioId, dto.getCantidad());
        return ResponseEntity.ok(carritoService.actualizarCantidad(usuarioId, productoId, dto));
    }

    @DeleteMapping("/items/{productoId}")
    @Operation(summary = "Quitar un producto del carrito")
    public ResponseEntity<CarritoResponseDTO> eliminarItem(@AuthenticationPrincipal Long usuarioId,
                                                           @PathVariable Long productoId) {
        log.info("DELETE /api/v1/carritos/items/{} - USUARIO {}", productoId, usuarioId);
        return ResponseEntity.ok(carritoService.eliminarItem(usuarioId, productoId));
    }

    @DeleteMapping
    @Operation(summary = "Vaciar el carrito")
    public ResponseEntity<CarritoResponseDTO> vaciar(@AuthenticationPrincipal Long usuarioId) {
        log.info("DELETE /api/v1/carritos - USUARIO {}", usuarioId);
        return ResponseEntity.ok(carritoService.vaciar(usuarioId));
    }

    @PostMapping("/confirmar")
    @Operation(summary = "Confirmar la compra: descuenta stock, crea la orden (boleta) y vacía el carrito")
    public ResponseEntity<OrdenResponseDTO> confirmar(@AuthenticationPrincipal Long usuarioId,
                                                      @RequestHeader("Authorization") String authorization,
                                                      Authentication authentication) {
        log.info("POST /api/v1/carritos/confirmar - USUARIO {}", usuarioId);
        // El JwtFilter dejó el correo y el nombre del token en los "details"
        UsuarioTokenDTO usuario = authentication.getDetails() instanceof UsuarioTokenDTO datos ? datos : null;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(carritoService.confirmar(usuarioId, authorization, usuario));
    }
}
