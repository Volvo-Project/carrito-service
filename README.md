# carrito-service

Microservicio del **carrito de compras y las órdenes** de la tienda Volvo (DSY1104, Evaluación Final).
Spring Boot 4 · Java 21 · MySQL · Spring Security + JWT · RestClient · Swagger.

Valida la **existencia y el stock** de cada juego contra `producto-service`, descuenta el stock al
confirmar la compra y guarda la **orden** (boleta) para que el vendedor la consulte.

## Endpoints

El usuario **no va en la URL**: se toma del claim `id` del JWT que entrega `auth-service`.
Así un usuario no puede ver ni modificar el carrito de otro cambiando un número.

### Carrito (`/api/v1/carritos`): CLIENTE o ADMIN

| Método | Ruta | Body | Descripción | Errores |
|---|---|---|---|---|
| GET | `/api/v1/carritos` | — | Carrito del usuario (se crea vacío la primera vez) | 403 |
| POST | `/api/v1/carritos/items` | `{ "productoId": 5, "cantidad": 2 }` | Agrega un juego; si ya estaba, suma la cantidad | 400, 404, 409, 503 |
| PUT | `/api/v1/carritos/items/{productoId}` | `{ "cantidad": 3 }` | Cambia la cantidad (revalida stock) | 400, 404, 409, 503 |
| DELETE | `/api/v1/carritos/items/{productoId}` | — | Quita un juego | 404 |
| DELETE | `/api/v1/carritos` | — | Vacía el carrito | — |
| POST | `/api/v1/carritos/confirmar` | — | Revalida stock, lo descuenta en producto-service, **crea la orden** y vacía el carrito (201) | 400, 403, 409, 503 |

### Órdenes (`/api/v1/ordenes`)

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| GET | `/api/v1/ordenes` | VENDEDOR, ADMIN | Todas las órdenes, la más reciente primero |
| GET | `/api/v1/ordenes/mias` | CLIENTE, ADMIN | "Mis compras" del usuario del token |
| GET | `/api/v1/ordenes/{id}` | CLIENTE, VENDEDOR, ADMIN | Detalle; un cliente solo puede ver las suyas (si no, 403) |

### Códigos de error

| Código | Cuándo | Ejemplo de respuesta |
|---|---|---|
| 400 | Validación del body, id no numérico o carrito vacío al confirmar | `{ "cantidad": "LA CANTIDAD MINIMA ES 1" }` |
| 403 | Sin token, token inválido/expirado o rol sin permiso | `{ "ERROR": "NO TIENES PERMISOS PARA REALIZAR ESTA ACCIÓN" }` |
| 404 | El producto no existe (o está desactivado) o no está en el carrito | `{ "ERROR": "PRODUCTO CON EL ID 99 NO ENCONTRADO" }` |
| 409 | No alcanza el stock | `{ "ERROR": "STOCK INSUFICIENTE PARA: GOD OF WAR, DISPONIBLE: 2, SOLICITADO: 3" }` |
| 503 | producto-service no responde | `{ "ERROR": "El catálogo no está disponible, intente más tarde" }` |

Swagger: `http://localhost:8083/swagger-ui/index.html` · AWS: `http://34.237.105.65:8083/swagger-ui/index.html`
(botón **Authorize** para pegar el token del login de auth-service).

## Modelo de datos

```
carritos (1) ──< items_carrito          ordenes (1) ──< detalles_orden
  id, usuario_id (único),                 id, usuario_id, correo_usuario, nombre_usuario,
  fecha_actualizacion                     fecha, total_items, total
items_carrito: producto_id, nombre_producto, precio_unitario, cantidad
detalles_orden: producto_id, nombre_producto, precio_unitario, cantidad, subtotal
```

- En el **carrito** el subtotal y el total **se calculan** (cambian cada vez que se edita).
- En la **orden** se **guardan**: es un registro histórico que no debe cambiar si mañana sube el precio.
- `nombre_producto` y `precio_unitario` son una "foto" del producto al momento de agregarlo o comprar.

## Cómo se comunica con los otros servicios

```
React ──JWT──▶ carrito-service ──GET /productos/{id}──────────────▶ producto-service
                      │        ──PATCH /productos/{id}/descontar-stock (reenvía el JWT)
                      ▼
                    MySQL (db_carrito)
```

- `JwtFilter` valida la firma con el mismo `JWT_SECRET` que `auth-service` y `producto-service`,
  y deja el `id` (principal), el rol (`ROLE_...`) y el correo/nombre (details).
- `ProductoClient` usa `RestClient` y traduce las respuestas: 404 → `RecursoNoEncontradoException`,
  409 → `StockInsuficienteException`, sin conexión → `ServicioNoDisponibleException` (503).
- Al confirmar, **primero se valida el stock de todos los juegos** y recién después se descuenta,
  para no dejar compras a medias si uno no alcanza.

## Ejecutar

```bash
./mvnw spring-boot:run        # puerto 8083, necesita MySQL y producto-service
./mvnw test                   # 74 pruebas + reporte JaCoCo en target/site/jacoco/index.html
```

Las pruebas usan H2 en memoria (`src/test/resources/application.properties`): no necesitan MySQL.
Cobertura: **96 % de líneas**, 85 % de ramas.

Variables de entorno: `DB_URL`, `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`, `PRODUCTO_SERVICE_URL`, `CORS_ORIGINS`.

## Despliegue

GitHub Actions (`.github/workflows/main.yml`) corre las pruebas, sincroniza el código en la
máquina AWS y levanta el contenedor con `docker compose up -d --build carrito-service`.
En el servidor, `PRODUCTO_SERVICE_URL=http://producto-service:8082` (los contenedores se hablan por nombre).
