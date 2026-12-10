package ec.edu.espe.order.controller;

import ec.edu.espe.order.dto.CreateOrderItemRequest;
import ec.edu.espe.order.dto.CreateOrderRequest;
import ec.edu.espe.order.dto.InvoiceResponse;
import ec.edu.espe.order.dto.OrderAuditContext;
import ec.edu.espe.order.dto.OrderOperationResponse;
import ec.edu.espe.order.dto.OrderResponse;
import ec.edu.espe.order.dto.RejectOrderRequest;
import ec.edu.espe.order.dto.RemoveCartItemRequest;
import ec.edu.espe.order.dto.UpdateOrderStatusRequest;
import ec.edu.espe.order.service.OrderService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService service;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderOperationResponse create(
            @Valid @RequestBody CreateOrderRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            @RequestParam(defaultValue = "false") boolean checkout
    ) {
        return service.create(request, authorization, checkout);
    }

    @GetMapping
    public Page<OrderResponse> findAll(
            @PageableDefault(size = 20, sort = "createdAt",
                    direction = Sort.Direction.DESC) Pageable pageable,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        return service.findAll(pageable, authorization);
    }

    @GetMapping("/{id}/invoice")
    public InvoiceResponse getInvoice(
            @PathVariable UUID id,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        return service.getInvoice(id, authorization);
    }

    @GetMapping("/{id}")
    public OrderResponse findById(
            @PathVariable UUID id,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        return service.findById(id, authorization);
    }

    @PostMapping("/cart/items")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderOperationResponse addCartItem(
            @Valid @RequestBody CreateOrderItemRequest request,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        return service.addCartItem(request, authorization);
    }

    @GetMapping("/cart/{orderId}")
    public OrderResponse getCartById(
            @PathVariable UUID orderId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        return service.findById(orderId, authorization);
    }

    @GetMapping("/cart")
    public OrderResponse getCart(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        return service.getCart(authorization);
    }

    @DeleteMapping("/cart/items/{itemId}")
    public OrderOperationResponse removeCartItem(
            @PathVariable UUID itemId,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        return service.removeCartItem(itemId, authorization);
    }

    @PostMapping("/cart/items/remove")
    public OrderOperationResponse removeCartItemBySku(
            @Valid @RequestBody RemoveCartItemRequest requestBody,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            HttpServletRequest request
    ) {
        return service.removeCartItemBySku(
                requestBody,
                authorization,
                auditContext(request)
        );
    }

    @DeleteMapping("/cart")
    public OrderOperationResponse clearCartOrCancelPending(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            HttpServletRequest request
    ) {
        return service.clearCartOrCancelPending(
                authorization,
                auditContext(request)
        );
    }

    @PostMapping("/cart/checkout")
    public OrderOperationResponse checkoutCart(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization
    ) {
        return service.checkoutCart(authorization);
    }

    @PostMapping("/{id}/accept")
    public OrderOperationResponse accept(
            @PathVariable UUID id,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            HttpServletRequest request
    ) {
        return service.accept(id, authorization, auditContext(request));
    }

    @PostMapping("/{id}/reject")
    public OrderOperationResponse reject(
            @PathVariable UUID id,
            @Valid @RequestBody RejectOrderRequest requestBody,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            HttpServletRequest request
    ) {
        return service.reject(id, requestBody, authorization, auditContext(request));
    }

    @PatchMapping("/{id}/status")
    public OrderOperationResponse changeStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateOrderStatusRequest requestBody,
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization,
            HttpServletRequest request
    ) {
        return service.changeStatus(id, requestBody, authorization, auditContext(request));
    }

    private OrderAuditContext auditContext(HttpServletRequest request) {
        return new OrderAuditContext(
                request.getRemoteAddr(),
                request.getHeader("User-Agent"),
                request.getHeader("X-Request-Id")
        );
    }
}
