package cl.volvo.carritoservice.exception;

public class CarritoVacioException extends RuntimeException {
    public CarritoVacioException() {
        super("EL CARRITO ESTÁ VACÍO, NO HAY NADA QUE CONFIRMAR");
    }
}
