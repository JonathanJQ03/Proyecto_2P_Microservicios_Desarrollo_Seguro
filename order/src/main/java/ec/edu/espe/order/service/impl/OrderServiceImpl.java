package ec.edu.espe.order.service.impl;

import ec.edu.espe.order.client.AuthenticatedUser;
import ec.edu.espe.order.client.ProductDtos.ReserveItem;
import ec.edu.espe.order.client.ProductDtos.ReserveResponse;
import ec.edu.espe.order.client.ProductDtos.ReservedItem;
import ec.edu.espe.order.client.ProductDtos.ResolveItem;
import ec.edu.espe.order.client.ProductDtos.ResolveResponse;
import ec.edu.espe.order.client.ProductDtos.ResolvedProduct;
import ec.edu.espe.order.client.ProductServiceClient;
import ec.edu.espe.order.client.UserServiceClient;
import ec.edu.espe.order.dto.CreateOrderItemRequest;
import ec.edu.espe.order.dto.CreateOrderRequest;
import ec.edu.espe.order.dto.InvoiceCustomerResponse;
import ec.edu.espe.order.dto.InvoiceItemResponse;
import ec.edu.espe.order.dto.InvoiceResponse;
import ec.edu.espe.order.dto.OrderAuditContext;
import ec.edu.espe.order.dto.OrderAuditResponse;
import ec.edu.espe.order.dto.OrderItemResponse;
import ec.edu.espe.order.dto.OrderOperationResponse;
import ec.edu.espe.order.dto.OrderResponse;
import ec.edu.espe.order.dto.RejectOrderRequest;
import ec.edu.espe.order.dto.RemoveCartItemRequest;
import ec.edu.espe.order.dto.UpdateOrderStatusRequest;
import ec.edu.espe.order.entity.KnownProduct;
import ec.edu.espe.order.entity.Order;
import ec.edu.espe.order.entity.OrderAuditLog;
import ec.edu.espe.order.entity.OrderItem;
import ec.edu.espe.order.entity.OrderStatus;
import ec.edu.espe.order.exception.BussinessException;
import ec.edu.espe.order.repository.OrderAuditLogRepository;
import ec.edu.espe.order.repository.OrderRepository;
import ec.edu.espe.order.service.KnownProductService;
import ec.edu.espe.order.service.KnownUserService;
import ec.edu.espe.order.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("999999999999.99");

    private final OrderRepository repository;
    private final KnownUserService knownUserService;
    private final KnownProductService knownProductService;
    private final UserServiceClient userServiceClient;
    private final ProductServiceClient productServiceClient;
    private final OrderAuditLogRepository auditRepository;
    private final ObjectMapper objectMapper;

    @Override
    public OrderOperationResponse create(
            CreateOrderRequest request,
            String authorization,
            boolean checkout
    ) {

        AuthenticatedUser user = requireClient(authorization);
        // Resolve remote products before creating or mutating a local cart.
        // A missing SKU must leave the Orders database unchanged.
        List<ReserveItem> requested = resolveAndMerge(request.getItems());
        var knownUser = knownUserService.upsert(user);

        Order cart = repository.findCart(user.userId(), OrderStatus.CART)
                .orElse(null);

        boolean created = false;

        if (cart == null) {

            cart = new Order();
            cart.setUser(knownUser);
            cart.setStatus(OrderStatus.CART);
            cart.setTotal(BigDecimal.ZERO.setScale(2));

            cart = repository.saveAndFlush(cart);
            created = true;
        }

        if (request.getObservations() != null) {
            cart.setObservations(request.getObservations());
        }

        List<ReserveItem> totals = addExistingQuantities(cart, requested);

        ReserveResponse reservation;

        try {

            reservation = productServiceClient.reserve(
                    cart.getId(),
                    user.userId(),
                    totals
            );

        } catch (RuntimeException exception) {

            if (created) {
                repository.deleteById(cart.getId());
            }

            throw exception;
        }

        boolean confirmed = false;

        try {

            syncReservedItems(cart, reservation);
            recalculate(cart);

            Order saved = repository.saveAndFlush(cart);

            if (checkout) {

                productServiceClient.confirm(cart.getId());
                confirmed = true;

                saved.setStatus(OrderStatus.PENDING);
                saved.touch();

                saved = repository.saveAndFlush(saved);
            }

            return OrderOperationResponse.builder()
                    .message(
                            checkout
                                    ? "Pedido creado y stock descontado correctamente"
                                    : "Pedido guardado en el carrito y stock apartado correctamente"
                    )
                    .order(toResponse(saved))
                    .build();

        } catch (RuntimeException exception) {

            if (!confirmed) {
                releaseQuietly(reservation);
            }

            if (created && !confirmed) {
                repository.deleteById(cart.getId());
            }

            throw exception;
        }
    }

    @Override
    public OrderOperationResponse addCartItem(
            CreateOrderItemRequest request,
            String authorization
    ) {

        AuthenticatedUser user = requireClient(authorization);
        var knownUser = knownUserService.upsert(user);

        Order cart = repository.findCart(user.userId(), OrderStatus.CART)
                .orElse(null);

        boolean created = false;

        if (cart == null) {

            cart = new Order();
            cart.setUser(knownUser);
            cart.setStatus(OrderStatus.CART);
            cart.setTotal(BigDecimal.ZERO.setScale(2));

            cart = repository.saveAndFlush(cart);
            created = true;
        }

        ResolvedProduct resolved = resolveOne(request);
        int currentQuantity = existingQuantity(cart, resolved.productId());

        ReserveResponse reservation;

        try {

            reservation = productServiceClient.reserve(
                    cart.getId(),
                    user.userId(),
                    List.of(new ReserveItem(
                            resolved.productId(),
                            currentQuantity + request.getQuantity()
                    ))
            );

        } catch (RuntimeException exception) {

            if (created) {
                repository.deleteById(cart.getId());
            }

            throw exception;
        }

        try {

            syncReservedItems(cart, reservation);
            recalculate(cart);

            Order saved = repository.saveAndFlush(cart);

            return OrderOperationResponse.builder()
                    .message("Producto agregado o actualizado en el carrito correctamente")
                    .order(toResponse(saved))
                    .build();

        } catch (RuntimeException exception) {

            releaseQuietly(reservation);

            if (created) {
                repository.deleteById(cart.getId());
            }

            throw exception;
        }
    }

    @Override
    public OrderResponse getCart(String authorization) {

        AuthenticatedUser user = requireClient(authorization);

        Order cart = repository.findCart(user.userId(), OrderStatus.CART)
                .orElseThrow(() -> new BussinessException(
                        HttpStatus.NOT_FOUND,
                        "El carrito está vacío"
                ));

        return toResponse(cart);
    }

    @Override
    public OrderOperationResponse removeCartItem(UUID itemId, String authorization) {

        AuthenticatedUser user = requireClient(authorization);

        Order cart = repository.findCart(user.userId(), OrderStatus.CART)
                .orElseThrow(() -> new BussinessException(
                        HttpStatus.NOT_FOUND,
                        "El carrito está vacío"
                ));

        OrderItem item = requireItem(cart, itemId);

        if (item.getReservationId() != null) {
            productServiceClient.release(List.of(item.getReservationId()));
        }

        cart.removeItem(item);
        recalculate(cart);

        Order saved = repository.saveAndFlush(cart);

        return OrderOperationResponse.builder()
                .message("Producto eliminado del carrito y stock liberado correctamente")
                .order(toResponse(saved))
                .build();
    }

    @Override
    @Transactional
    public OrderOperationResponse removeCartItemBySku(
            RemoveCartItemRequest request,
            String authorization,
            OrderAuditContext context
    ) {

        AuthenticatedUser user = requireClient(authorization);

        Order cart = repository.findCart(user.userId(), OrderStatus.CART)
                .orElseThrow(() -> new BussinessException(
                        HttpStatus.NOT_FOUND,
                        "El carrito está vacío"
                ));

        String sku = request.getSku().trim();

        OrderItem item = cart.getItems().stream()
                .filter(existing -> sku.equalsIgnoreCase(existing.getProductSku()))
                .findFirst()
                .orElseThrow(() -> new BussinessException(
                        HttpStatus.NOT_FOUND,
                        "El producto no está en el carrito"
                ));

        if (request.getQuantity() > item.getQuantity()) {
            throw new BussinessException(
                    HttpStatus.CONFLICT,
                    "La cantidad a eliminar supera la cantidad en el carrito. "
                            + "Revisa la cantidad de productos."
            );
        }

        int newQuantity = item.getQuantity() - request.getQuantity();

        if (newQuantity == 0) {

            if (item.getReservationId() != null) {
                productServiceClient.release(List.of(item.getReservationId()));
            }

            cart.removeItem(item);

        } else {

            ReserveResponse reservation = productServiceClient.reserve(
                    cart.getId(),
                    user.userId(),
                    List.of(new ReserveItem(item.getProductId(), newQuantity))
            );

            syncReservedItems(cart, reservation);
        }

        recalculate(cart);

        Order saved = repository.saveAndFlush(cart);

        OrderAuditLog audit = recordAudit(
                user,
                saved,
                "CART_ITEM_REMOVED",
                OrderStatus.CART,
                OrderStatus.CART,
                "SKU " + sku + " cantidad eliminada: " + request.getQuantity(),
                context
        );

        return OrderOperationResponse.builder()
                .message("Producto eliminado del carrito y stock liberado correctamente")
                .order(toResponse(saved))
                .audit(toAuditResponse(audit))
                .build();
    }

    @Override
    @Transactional
    public OrderOperationResponse clearCartOrCancelPending(
            String authorization,
            OrderAuditContext context
    ) {

        AuthenticatedUser user = requireClient(authorization);

        Order cart = repository.findCart(user.userId(), OrderStatus.CART)
                .orElse(null);

        if (cart != null) {

            List<UUID> reservationIds = reservationIds(cart);

            if (!reservationIds.isEmpty()) {
                productServiceClient.release(reservationIds);
            }

            OrderAuditLog audit = recordAudit(
                    user,
                    cart,
                    "CART_CLEARED",
                    OrderStatus.CART,
                    OrderStatus.CANCELLED,
                    "Carrito eliminado por el cliente",
                    context
            );

            repository.delete(cart);

            return OrderOperationResponse.builder()
                    .message("Carrito eliminado y stock liberado correctamente")
                    .order(null)
                    .audit(toAuditResponse(audit))
                    .build();
        }

        Order pending = repository
                .findFirstByUser_UserIdAndStatusAndDeletedAtIsNullOrderByCreatedAtDesc(
                        user.userId(),
                        OrderStatus.PENDING
                )
                .orElseThrow(() -> new BussinessException(
                        HttpStatus.NOT_FOUND,
                        "No tienes carrito ni factura pendiente"
                ));

        List<UUID> reservationIds = reservationIds(pending);

        if (!reservationIds.isEmpty()) {
            productServiceClient.release(reservationIds);
        }

        pending.setStatus(OrderStatus.CANCELLED);
        pending.touch();

        Order saved = repository.saveAndFlush(pending);

        OrderAuditLog audit = recordAudit(
                user,
                saved,
                "CLIENT_CANCEL",
                OrderStatus.PENDING,
                OrderStatus.CANCELLED,
                "Factura cancelada por el cliente",
                context
        );

        return OrderOperationResponse.builder()
                .message("Factura cancelada correctamente y stock liberado")
                .order(toResponse(saved))
                .audit(toAuditResponse(audit))
                .build();
    }

    private List<UUID> reservationIds(Order order) {

        if (order.getItems() == null) {
            return List.of();
        }

        return order.getItems().stream()
                .map(OrderItem::getReservationId)
                .filter(Objects::nonNull)
                .toList();
    }

    @Override
    public OrderOperationResponse checkoutCart(String authorization) {

        AuthenticatedUser user = requireClient(authorization);

        Order cart = repository.findCart(user.userId(), OrderStatus.CART)
                .orElseThrow(() -> new BussinessException(
                        HttpStatus.NOT_FOUND,
                        "El carrito está vacío"
                ));

        if (cart.getItems() == null || cart.getItems().isEmpty()) {
            throw new BussinessException(
                    HttpStatus.CONFLICT,
                    "El carrito no tiene productos"
            );
        }

        productServiceClient.confirm(cart.getId());

        cart.setStatus(OrderStatus.PENDING);
        cart.touch();

        Order saved = repository.saveAndFlush(cart);

        return OrderOperationResponse.builder()
                .message("Compra confirmada correctamente")
                .order(toResponse(saved))
                .build();
    }

    @Override
    public Page<OrderResponse> findAll(Pageable pageable, String authorization) {

        requireRecaudador(authorization);

        return repository.findByDeletedAtIsNull(pageable)
                .map(this::toResponse);
    }

    @Override
    public OrderResponse findById(UUID id, String authorization) {

        AuthenticatedUser user = userServiceClient.me(authorization);
        Order order = requireOrder(id);

        if (order.getStatus() == OrderStatus.CANCELLED
                && !user.hasRole("RECAUDADOR")) {

            throw new BussinessException(
                    HttpStatus.FORBIDDEN,
                    "Solo el recaudador puede consultar órdenes canceladas"
            );
        }

        if (!user.hasRole("RECAUDADOR")
                && !order.getUserId().equals(user.userId())) {

            throw new BussinessException(
                    HttpStatus.FORBIDDEN,
                    "Solo el dueño de la orden o un RECAUDADOR puede consultarla"
            );
        }

        return toResponse(order);
    }

    @Override
    public InvoiceResponse getInvoice(UUID id, String authorization) {

        AuthenticatedUser user = userServiceClient.me(authorization);
        Order order = requireOrder(id);

        if (order.getStatus() == OrderStatus.CANCELLED
                && !user.hasRole("RECAUDADOR")) {

            throw new BussinessException(
                    HttpStatus.FORBIDDEN,
                    "Solo el recaudador puede consultar órdenes canceladas"
            );
        }

        if (!user.hasRole("RECAUDADOR")
                && !order.getUserId().equals(user.userId())) {

            throw new BussinessException(
                    HttpStatus.FORBIDDEN,
                    "Solo el dueño de la factura o un RECAUDADOR puede consultarla"
            );
        }

        OrderAuditLog accepted = auditRepository
                .findFirstByOrderIdAndActionOrderByCreatedAtDesc(id, "ACCEPT")
                .orElse(null);

        OrderAuditLog rejected = auditRepository
                .findFirstByOrderIdAndActionOrderByCreatedAtDesc(id, "REJECT")
                .orElse(null);

        List<InvoiceItemResponse> items = order.getItems() == null
                ? List.of()
                : order.getItems().stream()
                .map(item -> InvoiceItemResponse.builder()
                        .productId(item.getProductId())
                        .productSku(item.getProductSku())
                        .productName(item.getProductName())
                        .quantity(item.getQuantity())
                        .unitPrice(item.getUnitPrice())
                        .subtotal(item.getSubtotal())
                        .build())
                .toList();

        InvoiceCustomerResponse customer = order.getUser() == null
                ? null
                : InvoiceCustomerResponse.builder()
                .id(order.getUser().getUserId())
                .username(order.getUser().getUsername())
                .email(order.getUser().getEmail())
                .build();

        return InvoiceResponse.builder()
                .invoiceId(order.getId())
                .invoiceNumber(invoiceNumber(order))
                .orderId(order.getId())
                .status(invoiceStatus(order.getStatus()))
                .statusCode(order.getStatus().name())
                .issuedAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .customer(customer)
                .items(items)
                .subtotal(order.getTotal())
                .tax(BigDecimal.ZERO.setScale(2))
                .total(order.getTotal())
                .observations(order.getObservations())
                .acceptedBy(accepted == null ? null : accepted.getActorUsername())
                .acceptedAt(accepted == null ? null : accepted.getCreatedAt())
                .rejectedBy(rejected == null ? null : rejected.getActorUsername())
                .rejectedAt(rejected == null ? null : rejected.getCreatedAt())
                .rejectionReason(rejected == null ? null : rejected.getReason())
                .build();
    }

    private String invoiceStatus(OrderStatus status) {

        return switch (status) {
            case CART -> "CARRITO";
            case PENDING -> "EN ESPERA";
            case CONFIRMED -> "ACEPTADA";
            case COMPLETED -> "COMPLETADA";
            case CANCELLED -> "RECHAZADA";
        };
    }

    private String invoiceNumber(Order order) {

        String year = order.getCreatedAt() == null
                ? ""
                : String.valueOf(order.getCreatedAt().atZone(ZoneOffset.UTC).getYear());

        String shortId = order.getId().toString()
                .substring(0, 8)
                .toUpperCase();

        return "FAC-" + year + "-" + shortId;
    }

    @Override
    @Transactional
    public OrderOperationResponse accept(
            UUID id,
            String authorization,
            OrderAuditContext context
    ) {

        AuthenticatedUser actor = requireRecaudador(authorization);
        Order order = requireOrder(id);

        if (order.getStatus() != OrderStatus.PENDING) {
            throw new BussinessException(
                    HttpStatus.CONFLICT,
                    "Solo se pueden aceptar órdenes en estado PENDING"
            );
        }

        if (order.getUserId().equals(actor.userId())) {
            throw new BussinessException(
                    HttpStatus.FORBIDDEN,
                    "No puedes aceptar tu propia orden"
            );
        }

        OrderStatus previous = order.getStatus();

        order.setStatus(OrderStatus.CONFIRMED);
        order.touch();

        Order saved = repository.saveAndFlush(order);

        OrderAuditLog audit = recordAudit(
                actor,
                saved,
                "ACCEPT",
                previous,
                OrderStatus.CONFIRMED,
                null,
                context
        );

        return OrderOperationResponse.builder()
                .message("Orden aceptada y auditoría registrada correctamente")
                .order(toResponse(saved))
                .audit(toAuditResponse(audit))
                .build();
    }

    @Override
    @Transactional
    public OrderOperationResponse reject(
            UUID id,
            RejectOrderRequest request,
            String authorization,
            OrderAuditContext context
    ) {

        AuthenticatedUser actor = requireRecaudador(authorization);
        Order order = requireOrder(id);

        if (order.getStatus() != OrderStatus.PENDING) {
            throw new BussinessException(
                    HttpStatus.CONFLICT,
                    "Solo se pueden rechazar órdenes en estado PENDING"
            );
        }

        if (order.getUserId().equals(actor.userId())) {
            throw new BussinessException(
                    HttpStatus.FORBIDDEN,
                    "No puedes rechazar tu propia orden"
            );
        }

        List<UUID> reservationIds = order.getItems() == null
                ? List.of()
                : order.getItems().stream()
                .map(OrderItem::getReservationId)
                .filter(Objects::nonNull)
                .toList();

        if (!reservationIds.isEmpty()) {
            productServiceClient.release(reservationIds);
        }

        OrderStatus previous = order.getStatus();

        order.setStatus(OrderStatus.CANCELLED);
        order.touch();

        Order saved = repository.saveAndFlush(order);

        OrderAuditLog audit = recordAudit(
                actor,
                saved,
                "REJECT",
                previous,
                OrderStatus.CANCELLED,
                request.getReason(),
                context
        );

        return OrderOperationResponse.builder()
                .message("Orden rechazada, stock liberado y auditoría registrada correctamente")
                .order(toResponse(saved))
                .audit(toAuditResponse(audit))
                .build();
    }

    @Override
    @Transactional
    public OrderOperationResponse changeStatus(
            UUID id,
            UpdateOrderStatusRequest request,
            String authorization,
            OrderAuditContext context
    ) {

        AuthenticatedUser actor = requireRecaudador(authorization);
        Order order = requireOrder(id);

        if (order.getStatus() == OrderStatus.CART) {
            throw new BussinessException(
                    HttpStatus.CONFLICT,
                    "No se puede cambiar el estado de un carrito"
            );
        }

        if (order.getUserId().equals(actor.userId())) {
            throw new BussinessException(
                    HttpStatus.FORBIDDEN,
                    "No puedes cambiar el estado de tu propia orden"
            );
        }

        if (request.getStatus() == OrderStatus.CANCELLED
                && order.getStatus() == OrderStatus.PENDING) {

            List<UUID> reservationIds = order.getItems().stream()
                    .map(OrderItem::getReservationId)
                    .filter(Objects::nonNull)
                    .toList();

            productServiceClient.release(reservationIds);
        }

        OrderStatus previous = order.getStatus();
        order.setStatus(request.getStatus());
        order.touch();

        Order saved = repository.saveAndFlush(order);

        OrderAuditLog audit = recordAudit(
                actor,
                saved,
                "STATUS_CHANGE",
                previous,
                request.getStatus(),
                null,
                context
        );

        return OrderOperationResponse.builder()
                .message("Estado de la orden actualizado y auditoría registrada correctamente")
                .order(toResponse(saved))
                .audit(toAuditResponse(audit))
                .build();
    }

    private AuthenticatedUser requireRecaudador(String authorization) {

        AuthenticatedUser user = userServiceClient.me(authorization);

        if (!user.hasRole("RECAUDADOR")) {
            throw new BussinessException(
                    HttpStatus.FORBIDDEN,
                    "Solo un usuario con rol RECAUDADOR puede gestionar órdenes"
            );
        }

        return user;
    }

    private Order requireOrder(UUID id) {

        return repository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new BussinessException(
                        HttpStatus.NOT_FOUND,
                        "Orden no encontrada"
                ));
    }

    private String actorRole(AuthenticatedUser actor) {

        if (actor.hasRole("RECAUDADOR")) {
            return "RECAUDADOR";
        }

        if (actor.hasRole("CLIENTE")) {
            return "CLIENTE";
        }

        return "USER";
    }

    private OrderAuditLog recordAudit(
            AuthenticatedUser actor,
            Order order,
            String action,
            OrderStatus previousStatus,
            OrderStatus newStatus,
            String reason,
            OrderAuditContext context
    ) {

        String itemsJson;

        try {

            List<Map<String, Object>> items = order.getItems() == null
                    ? List.of()
                    : order.getItems().stream()
                    .map(item -> Map.<String, Object>of(
                            "productId", item.getProductId(),
                            "productSku", item.getProductSku(),
                            "productName", item.getProductName(),
                            "quantity", item.getQuantity(),
                            "unitPrice", item.getUnitPrice(),
                            "subtotal", item.getSubtotal()
                    ))
                    .toList();

            itemsJson = objectMapper.writeValueAsString(items);

        } catch (Exception exception) {
            itemsJson = "[]";
        }

        OrderAuditLog audit = OrderAuditLog.builder()
                .orderId(order.getId())
                .actorId(actor.userId())
                .actorUsername(actor.username())
                .actorRole(actorRole(actor))
                .action(action)
                .previousStatus(previousStatus.name())
                .newStatus(newStatus.name())
                .total(order.getTotal())
                .itemsJson(itemsJson)
                .customerId(order.getUserId())
                .customerUsername(
                        order.getUser() == null
                                ? ""
                                : order.getUser().getUsername()
                )
                .reason(reason)
                .ip(context == null ? null : context.ip())
                .userAgent(context == null ? null : context.userAgent())
                .requestId(context == null ? null : context.requestId())
                .createdAt(Instant.now())
                .build();

        return auditRepository.save(audit);
    }

    private OrderAuditResponse toAuditResponse(OrderAuditLog audit) {

        return OrderAuditResponse.builder()
                .id(audit.getId())
                .orderId(audit.getOrderId())
                .actorId(audit.getActorId())
                .actorUsername(audit.getActorUsername())
                .actorRole(audit.getActorRole())
                .action(audit.getAction())
                .previousStatus(audit.getPreviousStatus())
                .newStatus(audit.getNewStatus())
                .total(audit.getTotal())
                .customerId(audit.getCustomerId())
                .customerUsername(audit.getCustomerUsername())
                .reason(audit.getReason())
                .createdAt(audit.getCreatedAt())
                .build();
    }

    private ResolvedProduct resolveOne(CreateOrderItemRequest item) {

        ResolveResponse response = productServiceClient.resolve(
                List.of(new ResolveItem(
                        item.getProductId(),
                        item.getSku(),
                        item.getNombre()
                ))
        );

        if (response == null
                || response.items() == null
                || response.items().size() != 1) {

            throw new BussinessException(
                    HttpStatus.BAD_GATEWAY,
                    "El servicio de productos no devolvió el producto solicitado"
            );
        }

        return response.items().get(0);
    }

    private List<ReserveItem> resolveAndMerge(List<CreateOrderItemRequest> inputs) {

        List<ResolveItem> resolveItems = inputs.stream()
                .map(item -> new ResolveItem(
                        item.getProductId(),
                        item.getSku(),
                        item.getNombre()
                ))
                .toList();

        ResolveResponse response = productServiceClient.resolve(resolveItems);

        if (response == null
                || response.items() == null
                || response.items().size() != inputs.size()) {

            throw new BussinessException(
                    HttpStatus.BAD_GATEWAY,
                    "El servicio de productos no devolvió todos los productos"
            );
        }

        Map<UUID, Integer> quantities = new LinkedHashMap<>();

        for (int index = 0; index < inputs.size(); index++) {

            ResolvedProduct product = response.items().get(index);
            Integer quantity = inputs.get(index).getQuantity();

            quantities.merge(product.productId(), quantity, Integer::sum);
        }

        return quantities.entrySet().stream()
                .map(entry -> {

                    if (entry.getValue() > 100) {
                        throw new BussinessException(
                                HttpStatus.BAD_REQUEST,
                                "La cantidad máxima por producto es 100"
                        );
                    }

                    return new ReserveItem(entry.getKey(), entry.getValue());
                })
                .toList();
    }

    private AuthenticatedUser requireClient(String authorization) {

        AuthenticatedUser user = userServiceClient.me(authorization);

        if (!user.hasRole("CLIENTE")) {
            throw new BussinessException(
                    HttpStatus.FORBIDDEN,
                    "Solo un usuario con rol CLIENTE puede comprar"
            );
        }

        return user;
    }

    private void syncReservedItems(Order order, ReserveResponse reservation) {

        if (reservation == null
                || reservation.items() == null
                || reservation.items().isEmpty()) {

            throw new BussinessException(
                    HttpStatus.BAD_GATEWAY,
                    "El servicio de productos no devolvió las reservas"
            );
        }

        for (ReservedItem reserved : reservation.items()) {

            KnownProduct product = knownProductService.upsert(reserved);

            OrderItem item = order.getItems() == null
                    ? null
                    : order.getItems().stream()
                    .filter(existing -> reserved.productId().equals(existing.getProductId()))
                    .findFirst()
                    .orElse(null);

            if (item == null) {
                item = new OrderItem();
                order.addItem(item);
            }

            item.setProduct(product);
            item.setProductName(reserved.productName());
            item.setProductSku(reserved.productSku());
            item.setUnitPrice(reserved.unitPrice().setScale(2, RoundingMode.UNNECESSARY));
            item.setQuantity(reserved.quantity());
            item.setSubtotal(calculateLine(item.getUnitPrice(), item.getQuantity()));
            item.setReservationId(reserved.reservationId());
            item.setRemainingStock(reserved.remainingStock());
        }
    }

    private List<ReserveItem> addExistingQuantities(
            Order cart,
            List<ReserveItem> requested
    ) {

        return requested.stream()
                .map(item -> new ReserveItem(
                        item.productId(),
                        item.quantity() + existingQuantity(cart, item.productId())
                ))
                .toList();
    }

    private int existingQuantity(Order cart, UUID productId) {

        if (cart.getItems() == null) {
            return 0;
        }

        return cart.getItems().stream()
                .filter(item -> productId.equals(item.getProductId()))
                .mapToInt(OrderItem::getQuantity)
                .sum();
    }

    private OrderItem requireItem(Order order, UUID itemId) {

        return order.getItems().stream()
                .filter(item -> itemId.equals(item.getId()))
                .findFirst()
                .orElseThrow(() -> new BussinessException(
                        HttpStatus.NOT_FOUND,
                        "El ítem no pertenece al carrito"
                ));
    }

    private BigDecimal calculateLine(BigDecimal price, int quantity) {

        BigDecimal subtotal = price.multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.UNNECESSARY);

        checkAmount(subtotal);

        return subtotal;
    }

    private void recalculate(Order order) {

        if (order.getItems() == null || order.getItems().isEmpty()) {
            order.setTotal(BigDecimal.ZERO.setScale(2));
            order.touch();
            return;
        }

        BigDecimal total = order.getItems().stream()
                .map(OrderItem::getSubtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.UNNECESSARY);

        checkAmount(total);
        order.setTotal(total);
        order.touch();
    }

    private void checkAmount(BigDecimal amount) {

        if (amount.compareTo(MAX_AMOUNT) > 0) {
            throw new BussinessException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "El monto excede el máximo permitido DECIMAL(14,2)"
            );
        }
    }

    private void releaseQuietly(ReserveResponse reservation) {

        try {

            if (reservation == null || reservation.items() == null) {
                return;
            }

            List<UUID> reservationIds = reservation.items().stream()
                    .map(ReservedItem::reservationId)
                    .filter(Objects::nonNull)
                    .toList();

            productServiceClient.release(reservationIds);

        } catch (RuntimeException ignored) {
            // La compensación se reintenta en una siguiente operación.
        }
    }

    private OrderResponse toResponse(Order order) {

        List<OrderItemResponse> items = order.getItems() == null
                ? List.of()
                : order.getItems().stream()
                .map(item -> OrderItemResponse.builder()
                        .id(item.getId())
                        .productId(item.getProductId())
                        .productName(item.getProductName())
                        .productSku(item.getProductSku())
                        .unitPrice(item.getUnitPrice())
                        .quantity(item.getQuantity())
                        .subtotal(item.getSubtotal())
                        .remainingStock(item.getRemainingStock())
                        .build())
                .toList();

        return OrderResponse.builder()
                .id(order.getId())
                .userId(order.getUserId())
                .status(order.getStatus())
                .observations(order.getObservations())
                .total(order.getTotal())
                .version(order.getVersion())
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .items(items)
                .build();
    }
}
