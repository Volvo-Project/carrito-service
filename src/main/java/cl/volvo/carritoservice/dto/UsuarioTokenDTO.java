package cl.volvo.carritoservice.dto;

/**
 * Datos del usuario que vienen dentro del JWT (además del id y el rol).
 * El JwtFilter los deja en los "details" de la autenticación y se guardan en la orden,
 * para que el vendedor sepa quién compró sin tener que preguntarle a auth-service.
 */
public record UsuarioTokenDTO(String correo, String nombre) {
}
