package ec.edu.espe.order.service;

import ec.edu.espe.order.dto.CreateOrderItemRequest;
import ec.edu.espe.order.dto.CreateOrderRequest;
import ec.edu.espe.order.dto.InvoiceResponse;
import ec.edu.espe.order.dto.OrderAuditContext;
import ec.edu.espe.order.dto.OrderOperationResponse;
import ec.edu.espe.order.dto.OrderResponse;
import ec.edu.espe.order.dto.RejectOrderRequest;
import ec.edu.espe.order.dto.RemoveCartItemRequest;
import ec.edu.espe.order.dto.UpdateOrderStatusRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.UUID;

public interface OrderService {

    OrderOperationResponse create(CreateOrderRequest request, String authorization, boolean checkout);

    OrderOperationResponse addCartItem(CreateOrderItemRequest request, String authorization);

    OrderResponse getCart(String authorization);

    OrderOperationResponse removeCartItem(UUID itemId, String authorization);

    OrderOperationResponse removeCartItemBySku(
            RemoveCartItemRequest request,
            String authorization,
            OrderAuditContext context
    );

    OrderOperationResponse clearCartOrCancelPending(
            String authorization,
            OrderAuditContext context
    );

    OrderOperationResponse checkoutCart(String authorization);

    Page<OrderResponse> findAll(Pageable pageable, String authorization);

    OrderResponse findById(UUID id, String authorization);

    InvoiceResponse getInvoice(UUID id, String authorization);

    OrderOperationResponse accept(UUID id, String authorization, OrderAuditContext context);

    OrderOperationResponse reject(
            UUID id,
            RejectOrderRequest request,
            String authorization,
            OrderAuditContext context
    );

    OrderOperationResponse changeStatus(
            UUID id,
            UpdateOrderStatusRequest request,
            String authorization,
            OrderAuditContext context
    );
}
