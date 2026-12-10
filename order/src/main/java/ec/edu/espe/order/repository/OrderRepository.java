package ec.edu.espe.order.repository;

import ec.edu.espe.order.entity.Order;
import ec.edu.espe.order.entity.OrderStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {

    @EntityGraph(attributePaths = {"items", "items.product", "user"})
    Optional<Order> findByIdAndDeletedAtIsNull(UUID id);

    @EntityGraph(attributePaths = {"items", "items.product", "user"})
    Page<Order> findByDeletedAtIsNull(Pageable pageable);

    @EntityGraph(attributePaths = {"items", "items.product", "user"})
    @Query("""
            select o from Order o
            where o.user.userId = :userId
              and o.status = :status
              and o.deletedAt is null
            order by o.createdAt desc
            """)
    Optional<Order> findCart(
            @Param("userId") UUID userId,
            @Param("status") OrderStatus status
    );

    @EntityGraph(attributePaths = {"items", "items.product", "user"})
    Optional<Order> findFirstByUser_UserIdAndStatusAndDeletedAtIsNullOrderByCreatedAtDesc(
            UUID userId,
            OrderStatus status
    );

    @EntityGraph(attributePaths = {"items", "items.product", "user"})
    @Query("""
            select o from Order o
            where o.user.userId = :userId
              and o.deletedAt is null
            """)
    Page<Order> findByUserId(
            @Param("userId") UUID userId,
            Pageable pageable
    );
}
