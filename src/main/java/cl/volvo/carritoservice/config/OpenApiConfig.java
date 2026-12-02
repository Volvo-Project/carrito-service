package cl.volvo.carritoservice.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Swagger: http://localhost:8083/swagger-ui/index.html
 * El botón "Authorize" permite pegar el token JWT (sin escribir "Bearer").
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI carritoOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Volvo - Microservicio de Carrito")
                        .version("1.0.0")
                        .description("API REST del carrito de compras de la tienda Volvo. "
                                + "Valida existencia y stock contra producto-service. "
                                + "El usuario se identifica con el JWT (claim 'id'), no con la URL."))
                .servers(List.of(
                        new Server().url("http://localhost:8083").description("Servidor local"),
                        new Server().url("http://34.237.105.65:8083").description("AWS")
                ))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }
}
