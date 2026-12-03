package cl.volvo.carritoservice.repository;

import cl.volvo.carritoservice.model.DetalleOrden;
import cl.volvo.carritoservice.model.Orden;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@DisplayName("PRUEBAS DEL REPOSITORY DE ÓRDENES (H2 EN MEMORIA)")
class OrdenRepositoryTest {

    @Autowired
    private TestEntityManager em;

    @Autowired
    private OrdenRepository ordenRepository;

    private Orden orden(Long usuarioId, LocalDateTime fecha) {
        Orden orden = new Orden(null, usuarioId, "u@volvo.cl", "U", fecha, 1, 1000, new ArrayList<>());
        orden.getDetalles().add(new DetalleOrden(null, orden, 5L, "God of War", 1000, 1, 1000));
        return orden;
    }

    @Test
    @DisplayName("findAllByOrderByFechaDesc: LA ORDEN MÁS NUEVA VA PRIMERO")
    void todasOrdenadasPorFecha() {
        LocalDateTime ahora = LocalDateTime.now();
        em.persist(orden(7L, ahora.minusDays(2)));
        em.persist(orden(8L, ahora));
        em.persist(orden(7L, ahora.minusDays(1)));

        List<Orden> r = ordenRepository.findAllByOrderByFechaDesc();

        assertEquals(3, r.size());
        assertEquals(8L, r.get(0).getUsuarioId());
        assertTrue(r.get(1).getFecha().isAfter(r.get(2).getFecha()));
    }

    @Test
    @DisplayName("findByUsuarioIdOrderByFechaDesc: SOLO LAS DEL USUARIO")
    void soloDelUsuario() {
        em.persist(orden(7L, LocalDateTime.now()));
        em.persist(orden(8L, LocalDateTime.now()));

        List<Orden> r = ordenRepository.findByUsuarioIdOrderByFechaDesc(7L);

        assertEquals(1, r.size());
        assertEquals(7L, r.get(0).getUsuarioId());
    }

    @Test
    @DisplayName("CASCADE: AL GUARDAR LA ORDEN SE GUARDAN SUS DETALLES")
    void cascadeDetalles() {
        Orden guardada = ordenRepository.save(orden(7L, LocalDateTime.now()));
        em.flush();
        em.clear();

        Orden leida = ordenRepository.findById(guardada.getId()).orElseThrow();
        assertEquals(1, leida.getDetalles().size());
        assertEquals("God of War", leida.getDetalles().get(0).getNombreProducto());
    }
}
