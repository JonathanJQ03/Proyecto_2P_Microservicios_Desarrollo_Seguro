package ec.edu.espe.order.client;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import ec.edu.espe.order.client.ProductDtos.ConfirmRequest;
import ec.edu.espe.order.client.ProductDtos.ReleaseRequest;
import ec.edu.espe.order.client.ProductDtos.ReserveItem;
import ec.edu.espe.order.client.ProductDtos.ReserveRequest;
import ec.edu.espe.order.client.ProductDtos.ReserveResponse;
import ec.edu.espe.order.client.ProductDtos.ResolveItem;
import ec.edu.espe.order.client.ProductDtos.ResolveRequest;
import ec.edu.espe.order.client.ProductDtos.ResolveResponse;
import ec.edu.espe.order.exception.BussinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.UUID;

@Component
public class ProductServiceClient {

    private final RestClient client;
    private final String internalToken;
    private final ObjectMapper objectMapper;

    public ProductServiceClient(
            @Value("${services.products.url:http://localhost:8000}") String baseUrl,
            @Value("${services.internal-token:}") String internalToken,
            ObjectMapper objectMapper
    ) {
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .build();
        this.internalToken = internalToken;
        this.objectMapper = objectMapper;
    }

    public ResolveResponse resolve(List<ResolveItem> items) {

        try {

            return client.post()
                    .uri("/api/v1/internal/inventory/resolve")
                    .header("X-Internal-Token", internalToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ResolveRequest(items))
                    .retrieve()
                    .body(ResolveResponse.class);

        } catch (RestClientResponseException exception) {

            throw translate(exception);

        } catch (RestClientException exception) {

            throw new BussinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No fue posible consultar los productos"
            );
        }
    }

    public ReserveResponse reserve(
            UUID orderId,
            UUID userId,
            List<ReserveItem> items
    ) {

        try {

            return client.post()
                    .uri("/api/v1/internal/inventory/reserve")
                    .header("X-Internal-Token", internalToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ReserveRequest(orderId, userId, items))
                    .retrieve()
                    .body(ReserveResponse.class);

        } catch (RestClientResponseException exception) {

            throw translate(exception);

        } catch (RestClientException exception) {

            throw new BussinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No fue posible comunicarse con el servicio de productos"
            );
        }
    }

    public void release(List<UUID> reservationIds) {

        if (reservationIds == null || reservationIds.isEmpty()) {
            return;
        }

        try {

            client.post()
                    .uri("/api/v1/internal/inventory/release")
                    .header("X-Internal-Token", internalToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ReleaseRequest(reservationIds))
                    .retrieve()
                    .toBodilessEntity();

        } catch (RestClientException exception) {

            throw new BussinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No fue posible liberar las reservas de stock"
            );
        }
    }

    public void confirm(UUID orderId) {

        try {

            client.post()
                    .uri("/api/v1/internal/inventory/confirm")
                    .header("X-Internal-Token", internalToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new ConfirmRequest(orderId))
                    .retrieve()
                    .toBodilessEntity();

        } catch (RestClientResponseException exception) {

            throw translate(exception);

        } catch (RestClientException exception) {

            throw new BussinessException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "No fue posible confirmar las reservas de stock"
            );
        }
    }

    private BussinessException translate(RestClientResponseException exception) {

        String detail = "Error al procesar el stock en el servicio de productos";

        try {

            JsonNode body = objectMapper.readTree(exception.getResponseBodyAsString());

            if (body.hasNonNull("detail")) {
                detail = body.path("detail").asText();
            }

        } catch (Exception ignored) {
            // Se conserva el mensaje genérico.
        }

        if (exception.getStatusCode().value() == 404) {
            return new BussinessException(HttpStatus.NOT_FOUND, detail);
        }

        if (exception.getStatusCode().value() == 409) {
            return new BussinessException(HttpStatus.CONFLICT, detail);
        }

        if (exception.getStatusCode().value() == 400) {
            return new BussinessException(HttpStatus.BAD_REQUEST, detail);
        }

        return new BussinessException(
                HttpStatus.SERVICE_UNAVAILABLE,
                detail
        );
    }
}
