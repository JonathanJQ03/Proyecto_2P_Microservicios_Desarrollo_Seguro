package ec.edu.espe.order.client;

import tools.jackson.databind.JsonNode;
import ec.edu.espe.order.exception.BussinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
public class UserServiceClient {

    private final RestClient client;

    public UserServiceClient(
            @Value("${services.users.url:http://localhost:3001}") String baseUrl
    ) {
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .build();
    }

    public AuthenticatedUser me(String authorization) {

        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new BussinessException(
                    HttpStatus.UNAUTHORIZED,
                    "Se requiere un token Bearer"
            );
        }

        try {

            JsonNode body = client.get()
                    .uri("/api/v1/auth/me")
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .retrieve()
                    .body(JsonNode.class);

            if (body == null || !body.hasNonNull("userId")) {
                throw new BussinessException(
                        HttpStatus.BAD_GATEWAY,
                        "Respuesta inválida del servicio de usuarios"
                );
            }

            List<String> roles = new ArrayList<>();

            if (body.path("roles").isArray()) {
                body.path("roles").forEach(role -> roles.add(role.asText()));
            }

            return new AuthenticatedUser(
                    UUID.fromString(body.path("userId").asText()),
                    body.path("username").asText(),
                    body.path("email").asText(),
                    roles
            );

        } catch (RestClientResponseException exception) {

            if (exception.getStatusCode().value() == 401) {
                throw new BussinessException(
                        HttpStatus.UNAUTHORIZED,
                        "Token inválido o sesión expirada"
                );
            }

            if (exception.getStatusCode().value() == 403) {
                throw new BussinessException(
                        HttpStatus.FORBIDDEN,
                        "Acceso denegado por el servicio de usuarios"
                );
            }

            throw new BussinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "El servicio de usuarios no está disponible"
            );

        } catch (RestClientException exception) {

            throw new BussinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No fue posible comunicarse con el servicio de usuarios"
            );
        }
    }
}
