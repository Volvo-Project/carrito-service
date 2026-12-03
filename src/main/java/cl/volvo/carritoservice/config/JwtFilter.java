package cl.volvo.carritoservice.config;

import cl.volvo.carritoservice.dto.UsuarioTokenDTO;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Se ejecuta UNA vez en cada petición, antes de llegar al controller.
 * Si viene "Authorization: Bearer <token>" y la firma es válida (mismo JWT_SECRET que auth-service),
 * deja registrado quién es el usuario (su id) y su rol, para que:
 *  - @PreAuthorize pueda revisar el rol
 *  - el controller obtenga el id con @AuthenticationPrincipal
 * Basado en el JwtFilter de producto-service; la diferencia es que aquí se usa el claim "id".
 */
@Slf4j
@Component
public class JwtFilter extends OncePerRequestFilter {

    private final SecretKey key;

    public JwtFilter(@Value("${jwt.secret}") String secret) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");

        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            try {
                Claims claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
                String rol = claims.get("rol", String.class);
                Number id = claims.get("id", Number.class);   // auth-service pone el id del usuario en este claim

                if (id != null && rol != null) {
                    // El "principal" es el id del usuario (Long): el controller lo recibe con @AuthenticationPrincipal
                    UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                            id.longValue(), null, List.of(new SimpleGrantedAuthority("ROLE_" + rol)));
                    // Correo (subject) y nombre: se guardan en la orden al confirmar la compra
                    auth.setDetails(new UsuarioTokenDTO(claims.getSubject(), claims.get("nombre", String.class)));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                    log.debug("TOKEN VÁLIDO: USUARIO {} ({}) CON ROL {}", id, claims.getSubject(), rol);
                } else {
                    log.warn("TOKEN SIN CLAIM 'id' O 'rol'");
                }
            } catch (JwtException | IllegalArgumentException e) {
                log.warn("TOKEN INVÁLIDO: {}", e.getMessage());
            }
        }

        filterChain.doFilter(request, response);
    }
}
