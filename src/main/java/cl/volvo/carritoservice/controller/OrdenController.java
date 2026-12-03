package cl.volvo.carritoservice.controller;

import cl.volvo.carritoservice.dto.OrdenResponseDTO;
import cl.volvo.carritoservice.service.OrdenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/v1/ordenes")
@RequiredArgsConstructor
@Tag(name = "Órdenes", description = "ÓRDENES (BOLETAS) GENERADAS AL CONFIRMAR UNA COMPRA")
public class OrdenController {

    private final OrdenService ordenService;

    @GetMapping
    @PreAuthorize("hasAnyRole('VENDEDOR','ADMIN')")
    @Operation(summary = "Listar todas las órdenes (vendedor y administrador)")
    public ResponseEntity<List<OrdenResponseDTO>> listarTodas() {
        log.info("GET /api/v1/ordenes - LISTAR TODAS");
        return ResponseEntity.ok(ordenService.listarTodas());
    }

    @GetMapping("/mias")
    @PreAuthorize("hasAnyRole('CLIENTE','ADMIN')")
    @Operation(summary = "Mis compras: órdenes del usuario autenticado")
    public ResponseEntity<List<OrdenResponseDTO>> mias(@AuthenticationPrincipal Long usuarioId) {
        log.info("GET /api/v1/ordenes/mias - USUARIO {}", usuarioId);
        return ResponseEntity.ok(ordenService.listarDeUsuario(usuarioId));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CLIENTE','VENDEDOR','ADMIN')")
    @Operation(summary = "Detalle de una orden (un cliente solo puede ver las suyas)")
    public ResponseEntity<OrdenResponseDTO> obtener(@PathVariable Long id,
                                                    @AuthenticationPrincipal Long usuarioId,
                                                    Authentication authentication) {
        log.info("GET /api/v1/ordenes/{} - USUARIO {}", id, usuarioId);
        boolean puedeVerTodas = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_VENDEDOR") || a.getAuthority().equals("ROLE_ADMIN"));
        return ResponseEntity.ok(ordenService.obtener(id, usuarioId, puedeVerTodas));
    }
}
