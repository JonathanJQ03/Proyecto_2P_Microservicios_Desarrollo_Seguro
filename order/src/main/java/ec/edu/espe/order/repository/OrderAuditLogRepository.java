package ec.edu.espe.order.repository;

import ec.edu.espe.order.entity.OrderAuditLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface OrderAuditLogRepository extends JpaRepository<OrderAuditLog, UUID> {
}
