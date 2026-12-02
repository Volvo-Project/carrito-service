package cl.volvo.carritoservice.repository;

import cl.volvo.carritoservice.model.Carrito;
import cl.volvo.carritoservice.model.ItemCarrito;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@DisplayName("PRUEBAS DEL REPOSITORY DEL CARRITO (H2 EN MEMORIA)")
class CarritoRepositoryTest {

    @Autowired
    private TestEntityManager em;

    @Autowired
    private CarritoRepository carritoRepository;

    private Carrito carritoConItems(Long usuarioId, int cantidadItems) {
        Carrito carrito = new Carrito(null, usuarioId, LocalDateTime.now(), new ArrayList<>());
        for (int i = 1; i <= cantidadItems; i++) {
            carrito.getItems().add(new ItemCarrito(null, carrito, (long) i, "Juego " + i, 1000, 1));
        }
        return carrito;
    }

    @Test
    @DisplayName("findByUsuarioId: ENCUENTRA EL CARRITO DEL USUARIO")
    void findByUsuarioId_existe() {
        em.persist(carritoConItems(7L, 0));
        em.persist(carritoConItems(8L, 0));

        Optional<Carrito> resultado = carritoRepository.findByUsuarioId(7L);

        assertTrue(resultado.isPresent());
        assertEquals(7L, resultado.get().getUsuarioId());
    }

    @Test
    @DisplayName("findByUsuarioId: SI NO TIENE CARRITO DEVUELVE VACÍO")
    void findByUsuarioId_noExiste() {
        assertTrue(carritoRepository.findByUsuarioId(123L).isEmpty());
    }

    @Test
    @DisplayName("CASCADE: AL GUARDAR EL CARRITO SE GUARDAN SUS ITEMS")
    void cascade_guardaItems() {
        Carrito guardado = carritoRepository.save(carritoConItems(7L, 2));
        em.flush();
        em.clear();   // olvida lo que tiene en memoria para leer de verdad desde la BD

        Carrito leido = carritoRepository.findById(guardado.getId()).orElseThrow();
        assertEquals(2, leido.getItems().size());
    }

    @Test
    @DisplayName("ORPHAN REMOVAL: AL SACAR UN ITEM DE LA LISTA SE BORRA DE LA BD")
    void orphanRemoval_borraItem() {
        Carrito guardado = carritoRepository.save(carritoConItems(7L, 2));
        em.flush();

        guardado.getItems().remove(0);
        carritoRepository.save(guardado);
        em.flush();
        em.clear();

        Carrito leido = carritoRepository.findById(guardado.getId()).orElseThrow();
        assertEquals(1, leido.getItems().size());
    }
}
