package cl.volvo.carritoservice.repository;

import cl.volvo.carritoservice.model.Orden;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OrdenRepository extends JpaRepository<Orden, Long> {

    // Todas las órdenes, la más nueva primero (vista del vendedor)
    List<Orden> findAllByOrderByFechaDesc();

    // Las compras de un usuario, la más nueva primero ("Mis compras")
    List<Orden> findByUsuarioIdOrderByFechaDesc(Long usuarioId);
}
