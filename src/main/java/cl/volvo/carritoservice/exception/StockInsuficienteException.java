package cl.volvo.carritoservice.exception;

public class StockInsuficienteException extends RuntimeException {
    public StockInsuficienteException(String nombreProducto, Integer disponible,
                                      Integer solicitado) {
        super("STOCK INSUFICIENTE PARA: " + nombreProducto.toUpperCase() + ", DISPONIBLE: " +
                disponible + ", SOLICITADO: " + solicitado);
    }

    // Para cuando producto-service responde 409 y no tenemos los números exactos
    public StockInsuficienteException(String mensaje) {
        super(mensaje);
    }
}
