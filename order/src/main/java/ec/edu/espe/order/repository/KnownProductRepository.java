package ec.edu.espe.order.repository;

import ec.edu.espe.order.entity.KnownProduct;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface KnownProductRepository extends JpaRepository<KnownProduct, UUID> {
}
