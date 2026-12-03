package cl.volvo.carritoservice.config;

import cl.volvo.carritoservice.dto.UsuarioTokenDTO;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("PRUEBAS UNITARIAS DEL FILTRO JWT")
class JwtFilterTest {

    private static final String SECRET = "SecretoSoloParaLosTestsDelCarritoVolvo1234567890";

    private final JwtFilter filtro = new JwtFilter(SECRET);

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    private Authentication filtrar(String headerAuthorization) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (headerAuthorization != null) {
            request.addHeader("Authorization", headerAuthorization);
        }
        MockFilterChain chain = new MockFilterChain();
        filtro.doFilter(request, new MockHttpServletResponse(), chain);
        assertNotNull(chain.getRequest(), "EL FILTRO SIEMPRE DEBE DEJAR SEGUIR LA PETICIÓN");
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private String firmar(String secreto, Long id, String rol, Date expira) {
        var builder = Jwts.builder().subject("cliente@volvo.cl").claim("rol", rol).claim("nombre", "Ana");
        if (id != null) builder.claim("id", id);
        if (expira != null) builder.expiration(expira);
        return builder.signWith(Keys.hmacShaKeyFor(secreto.getBytes(StandardCharsets.UTF_8))).compact();
    }

    @Test
    @DisplayName("TOKEN VÁLIDO: EL PRINCIPAL ES EL ID (Long) Y EL ROL QUEDA CON PREFIJO ROLE_")
    void tokenValido() throws Exception {
        Authentication auth = filtrar("Bearer " + firmar(SECRET, 7L, "CLIENTE", null));

        assertNotNull(auth);
        assertEquals(7L, auth.getPrincipal());
        assertEquals("ROLE_CLIENTE", auth.getAuthorities().iterator().next().getAuthority());
        assertEquals(new UsuarioTokenDTO("cliente@volvo.cl", "Ana"), auth.getDetails());
    }

    @Test
    @DisplayName("SIN HEADER: NO AUTENTICA")
    void sinHeader() throws Exception {
        assertNull(filtrar(null));
    }

    @Test
    @DisplayName("HEADER SIN 'Bearer ': NO AUTENTICA")
    void sinBearer() throws Exception {
        assertNull(filtrar(firmar(SECRET, 7L, "CLIENTE", null)));
    }

    @Test
    @DisplayName("FIRMADO CON OTRO SECRETO: NO AUTENTICA")
    void firmaInvalida() throws Exception {
        assertNull(filtrar("Bearer " + firmar("OtroSecretoQueNoEsElDelSistema1234567890XYZ", 7L, "CLIENTE", null)));
    }

    @Test
    @DisplayName("TOKEN EXPIRADO: NO AUTENTICA")
    void expirado() throws Exception {
        Date ayer = new Date(System.currentTimeMillis() - 86_400_000);
        assertNull(filtrar("Bearer " + firmar(SECRET, 7L, "CLIENTE", ayer)));
    }

    @Test
    @DisplayName("TOKEN SIN CLAIM 'id': NO AUTENTICA")
    void sinId() throws Exception {
        assertNull(filtrar("Bearer " + firmar(SECRET, null, "CLIENTE", null)));
    }
}
